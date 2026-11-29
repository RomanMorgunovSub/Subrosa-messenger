package com.subrosa.desktop

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The desktop video-circle recorder used to tell ffmpeg its frames arrived at
 * TARGET_FPS while nothing measured whether the camera actually delivered
 * them that fast. A webcam dropping to ~7 fps therefore produced a clip that
 * played at double speed — reported live on 2026-11-29. Nothing in the build
 * could catch that, because the declared rate and the real one only diverge
 * at runtime, on a real camera.
 *
 * So this test fakes the camera: it writes frames whose timestamps are
 * deliberately NOT TARGET_FPS, builds the same concat list the recorder
 * builds, muxes with the same bundled ffmpeg, and measures the duration of
 * the resulting file. A clip whose length matches the wall-clock capture time
 * is the whole property that was missing.
 *
 * Not covered: the capture side (needs a camera) and audio/video alignment.
 */
class VideoCircleTimingTest {

    private fun writeFrames(dir: File, count: Int) {
        for (i in 0 until count) {
            val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            // Something different per frame, so a mis-ordered or repeated
            // frame would be visible if this ever needs eyeballing.
            g.color = java.awt.Color(i * 7 % 256, 40, 200)
            g.fillRect(0, 0, 64, 64)
            g.dispose()
            assertTrue(
                ImageIO.write(img, "jpg", File(dir, "frame_%05d.jpg".format(i))),
                "could not write test frame $i"
            )
        }
    }

    private fun ffprobeDurationSeconds(mp4: File): Double {
        // No ffprobe is bundled, so ask ffmpeg itself and read the Duration
        // line it prints for the input.
        val proc = ProcessBuilder(circleFfmpegPath(), "-i", mp4.absolutePath)
            .redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        proc.waitFor()
        val m = Regex("""Duration: (\d+):(\d+):(\d+)\.(\d+)""").find(out)
            ?: error("ffmpeg printed no Duration for ${mp4.name}:\n$out")
        val (h, min, sec, frac) = m.destructured
        return h.toInt() * 3600 + min.toInt() * 60 + sec.toInt() + ("0.$frac").toDouble()
    }

    @Test
    fun `a slow camera still produces a real-time clip`() {
        // 30 frames over 4 seconds is 7.5 fps — half of TARGET_FPS, which is
        // exactly the case that played at double speed.
        val frames = 30
        val wallMs = 4_000L
        val stepMs = wallMs / frames

        val dir = File(System.getProperty("java.io.tmpdir"), "subrosa_timing_${System.currentTimeMillis()}")
        dir.mkdirs()
        try {
            writeFrames(dir, frames)
            val t0 = 1_700_000_000_000L
            val times = (0 until frames).map { t0 + it * stepMs }
            val list = DesktopVideoCircleRecorder.buildConcatList(dir, times, t0 + wallMs)
            val listFile = File(dir, "frames.txt")
            listFile.writeText(list)

            // The last `file` line is repeated, so there is one more than the
            // frame count; one `duration` per frame.
            assertEquals(frames, Regex("^duration ", RegexOption.MULTILINE).findAll(list).count(),
                "one duration per frame expected")
            assertEquals(frames + 1, Regex("^file ", RegexOption.MULTILINE).findAll(list).count(),
                "the final frame must be listed twice for its duration to apply")

            val out = File(dir, "out.mp4")
            val proc = ProcessBuilder(
                circleFfmpegPath(), "-v", "quiet", "-y",
                "-f", "concat", "-safe", "0", "-i", listFile.absolutePath,
                "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-r", "15", "-vsync", "cfr",
                "-movflags", "+faststart", out.absolutePath
            ).redirectErrorStream(true).start()
            proc.inputStream.readBytes()
            assertEquals(0, proc.waitFor(), "ffmpeg could not mux the concat list")
            assertTrue(out.length() > 0L, "muxed file is empty")

            val seconds = ffprobeDurationSeconds(out)
            // Within 10% of the real 4 seconds. The old code would have
            // produced 30/15 = 2.0s here, which this range excludes.
            assertTrue(seconds in 3.6..4.4,
                "expected about ${wallMs / 1000.0}s of video, got ${seconds}s")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `durations follow the gaps between frames, not a fixed rate`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "subrosa_timing_g_${System.currentTimeMillis()}")
        dir.mkdirs()
        try {
            val t0 = 1_700_000_000_000L
            // 200ms, then 50ms, then held for 300ms.
            val times = listOf(t0, t0 + 200, t0 + 250)
            val list = DesktopVideoCircleRecorder.buildConcatList(dir, times, t0 + 550)
            val durations = Regex("""^duration ([0-9.]+)""", RegexOption.MULTILINE)
                .findAll(list).map { it.groupValues[1].toDouble() }.toList()
            assertEquals(listOf(0.2, 0.05, 0.3), durations)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `a stalled camera is clamped instead of freezing the clip`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "subrosa_timing_c_${System.currentTimeMillis()}")
        dir.mkdirs()
        try {
            val t0 = 1_700_000_000_000L
            // A 30-second gap (machine asleep) and a 0ms duplicate.
            val times = listOf(t0, t0 + 30_000, t0 + 30_000)
            val list = DesktopVideoCircleRecorder.buildConcatList(dir, times, t0 + 30_000)
            val durations = Regex("""^duration ([0-9.]+)""", RegexOption.MULTILINE)
                .findAll(list).map { it.groupValues[1].toDouble() }.toList()
            assertEquals(listOf(1.0, 0.01, 0.01), durations)
        } finally {
            dir.deleteRecursively()
        }
    }
}
