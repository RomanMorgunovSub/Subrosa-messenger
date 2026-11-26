package com.subrosa.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.DataInputStream
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

/**
 * Plays a video circle inside the application.
 *
 * Why this exists: until now the desktop client decrypted a received circle to
 * a temp file and handed it to `Desktop.getDesktop().open()`, i.e. to whatever
 * the OS has registered for .mp4. That is KL-34 in
 * docs/KNOWN_SECURITY_ISSUES.md — the content is short-lived, but the external
 * player's own record of it is not: its recent-items list, the Windows Recent
 * folder and Jump List, Explorer's MRU, a thumbnail cache. Secure-deleting our
 * temp file reaches none of those, and every one of them names Subrosa.
 *
 * Playback is driven by ffmpeg, which is already in the build (JAVE2's bundled
 * binary, the same one the recorder muxes with) — no new dependency, and no
 * decoder written here:
 *
 *  - video: one ffmpeg process writing raw RGB frames to a pipe, read one
 *    frame at a time. Frames are never all held at once and never touch the
 *    disk; a 60-second circle at 480x480 would be 829 MB if preloaded, which
 *    is why this streams instead.
 *  - audio: a second ffmpeg writing raw 16-bit PCM, played through a
 *    `Clip`. Raw PCM rather than WAV because ffmpeg writing to a pipe cannot
 *    backfill the RIFF length fields, and `AudioSystem` rejects the result.
 *
 * When there is sound, the clip's own position drives frame selection, so
 * picture and sound cannot drift apart over a long circle. Without sound the
 * wall clock drives it.
 *
 * Residual leak, unchanged: the decrypted .mp4 still exists as a temp file for
 * as long as it is playing, because ffmpeg needs a seekable input. It is
 * secure-deleted when the player closes rather than after the five-minute
 * attachment TTL, so its lifetime is now the length of the playback. A hard
 * kill mid-playback still leaves it, which is KL-10.
 */

internal const val PLAY_SIZE = 360
internal const val PLAY_FPS = 15
internal const val AUDIO_RATE = 44100

internal fun circleFfmpegPath(): String =
    ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator().executablePath

/** Raw mono 16-bit PCM, or null when the circle has no audio track.
 *  Raw rather than WAV because ffmpeg writing to a pipe cannot backfill the
 *  RIFF length fields, and `AudioSystem` rejects what comes out. */
internal fun decodeCirclePcm(mp4: File): ByteArray? = try {
    val proc = ProcessBuilder(
        circleFfmpegPath(), "-v", "quiet", "-i", mp4.absolutePath,
        "-vn", "-f", "s16le", "-acodec", "pcm_s16le",
        "-ar", AUDIO_RATE.toString(), "-ac", "1", "pipe:1"
    ).start()
    val bytes = proc.inputStream.readBytes()
    proc.waitFor()
    if (bytes.size > 1024) bytes else null
} catch (e: Exception) {
    DesktopLog.e("VideoCirclePlayer", "audio decode failed — ${e.message}")
    null
}

/** ffmpeg writing raw RGB frames of exactly PLAY_SIZE*PLAY_SIZE*3 bytes to a
 *  pipe. Streamed, never buffered whole: a 60-second circle preloaded at
 *  480x480 would be 829 MB. */
internal fun startCircleVideo(mp4: File): Process = ProcessBuilder(
    circleFfmpegPath(), "-v", "quiet", "-i", mp4.absolutePath,
    "-f", "rawvideo", "-pix_fmt", "rgb24",
    "-vf", "scale=$PLAY_SIZE:$PLAY_SIZE",
    "-r", PLAY_FPS.toString(), "pipe:1"
).start()

/** One playback. Not reusable: construct, [run], then let it go. */
private class VideoCirclePlayback(private val mp4: File) {

    @Volatile private var stopped = false
    private var videoProc: Process? = null
    private var clip: Clip? = null

    fun stop() {
        stopped = true
        runCatching { clip?.stop(); clip?.close() }
        runCatching { videoProc?.destroyForcibly() }
    }

    /**
     * Decodes and renders until the stream ends or [stop] is called.
     * Returns false if nothing could be decoded at all.
     */
    suspend fun run(onFrame: (ImageBitmap) -> Unit, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val pcm = decodeCirclePcm(mp4)
            if (stopped) return@withContext true

            val proc = try {
                startCircleVideo(mp4)
            } catch (e: Exception) {
                DesktopLog.e("VideoCirclePlayer", "ffmpeg failed to start — ${e.message}")
                return@withContext false
            }
            videoProc = proc

            if (pcm != null) {
                runCatching {
                    val format = AudioFormat(AUDIO_RATE.toFloat(), 16, 1, true, false)
                    val stream = AudioInputStream(pcm.inputStream(), format, pcm.size.toLong() / 2)
                    clip = AudioSystem.getClip().also { it.open(stream) }
                }.onFailure {
                    DesktopLog.e("VideoCirclePlayer", "audio line unavailable — ${it.message}")
                }
            }

            val frameBytes = PLAY_SIZE * PLAY_SIZE * 3
            val buffer = ByteArray(frameBytes)
            val pixels = IntArray(PLAY_SIZE * PLAY_SIZE)
            val input = DataInputStream(proc.inputStream.buffered(frameBytes * 2))

            // Total frame count is not known in advance (the container's
            // duration is not trusted here), so progress is shown against the
            // audio length when there is audio, and left at zero otherwise.
            val totalMicros = pcm?.let { it.size.toLong() * 1_000_000L / (AUDIO_RATE * 2L) } ?: 0L

            var index = 0
            var decodedAny = false
            val startedAt = System.nanoTime()
            clip?.start()

            try {
                while (!stopped) {
                    try {
                        input.readFully(buffer)
                    } catch (_: Exception) {
                        break   // end of stream, or the process was destroyed
                    }
                    decodedAny = true

                    var p = 0
                    for (i in pixels.indices) {
                        val r = buffer[p].toInt() and 0xFF
                        val g = buffer[p + 1].toInt() and 0xFF
                        val b = buffer[p + 2].toInt() and 0xFF
                        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        p += 3
                    }
                    val img = BufferedImage(PLAY_SIZE, PLAY_SIZE, BufferedImage.TYPE_INT_RGB)
                    img.setRGB(0, 0, PLAY_SIZE, PLAY_SIZE, pixels, 0, PLAY_SIZE)
                    val bitmap = img.toComposeImageBitmap()

                    // Hold this frame until its moment. With sound, the clip's
                    // own position is the clock, so picture and sound cannot
                    // drift; without it, elapsed wall time is.
                    val dueMicros = index.toLong() * 1_000_000L / PLAY_FPS
                    while (!stopped) {
                        val nowMicros = clip?.microsecondPosition
                            ?: ((System.nanoTime() - startedAt) / 1_000L)
                        val waitMs = (dueMicros - nowMicros) / 1000L
                        if (waitMs <= 0L) break
                        kotlinx.coroutines.delay(minOf(waitMs, 50L))
                    }
                    if (stopped) break

                    withContext(Dispatchers.Main) {
                        onFrame(bitmap)
                        if (totalMicros > 0L) {
                            onProgress((dueMicros.toFloat() / totalMicros).coerceIn(0f, 1f))
                        }
                    }
                    index++
                }
            } finally {
                runCatching { clip?.stop(); clip?.close() }
                runCatching { proc.destroy() }
            }
            decodedAny
        }
}

/**
 * The player itself. [onClose] is expected to delete the decrypted file — this
 * composable does not own it.
 */
@Composable
fun VideoCirclePlayerDialog(file: File, onClose: () -> Unit) {
    val s = LocalStrings.current
    var frame by remember(file) { mutableStateOf<ImageBitmap?>(null) }
    var progress by remember(file) { mutableStateOf(0f) }
    var failed by remember(file) { mutableStateOf(false) }

    val playback = remember(file) { VideoCirclePlayback(file) }
    DisposableEffect(file) { onDispose { playback.stop() } }

    LaunchedEffect(file) {
        val ok = playback.run(onFrame = { frame = it }, onProgress = { progress = it })
        if (!ok) failed = true else onClose()
    }

    Dialog(onDismissRequest = onClose) {
        Surface(
            color = Color.Transparent,
            modifier = Modifier.size(420.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(400.dp)) {
                    val strokePx = 4.dp.toPx()
                    val inset = strokePx / 2f
                    drawArc(
                        color = SubrosaTheme.textSecondary.copy(alpha = 0.35f),
                        startAngle = -90f, sweepAngle = 360f, useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = SubrosaTheme.accent,
                            startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(386.dp)
                        .clip(CircleShape)
                        .background(SubrosaTheme.card),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = frame
                    when {
                        failed -> Text(s.chatVideoPlaybackFailed,
                            color = SubrosaTheme.textSecondary, fontSize = 15.sp)
                        bmp != null -> Image(
                            bitmap = bmp,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        else -> CircularProgressIndicator(color = SubrosaTheme.accent)
                    }
                }
            }
        }
    }
}
