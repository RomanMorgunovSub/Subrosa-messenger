package com.subrosa.desktop

import java.io.DataInputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Exercises the decode side of the in-app video-circle player against a real
 * file, because "it compiles" says nothing about a pipeline made of two
 * ffmpeg processes.
 *
 * The clip is generated here with the same bundled ffmpeg the player uses, so
 * the test also proves that binary is present and runnable in this build —
 * which is the whole reason playback needs no new dependency.
 *
 * Not covered: the Compose side (frame rendering, the progress ring) and
 * audio/video sync, which needs a sound line and a clock.
 */
class VideoCirclePlaybackTest {

    private val seconds = 2

    private fun makeClip(withAudio: Boolean): File {
        val out = File.createTempFile("Subrosa_test_circle_", ".mp4")
        out.delete()
        val args = mutableListOf(
            circleFfmpegPath(), "-v", "quiet", "-y",
            "-f", "lavfi", "-i", "testsrc=size=480x480:rate=15:duration=$seconds"
        )
        if (withAudio) {
            args += listOf("-f", "lavfi", "-i", "sine=frequency=440:duration=$seconds")
        }
        args += listOf("-c:v", "libx264", "-pix_fmt", "yuv420p")
        if (withAudio) args += listOf("-c:a", "aac", "-shortest")
        args += listOf("-movflags", "+faststart", out.absolutePath)

        val proc = ProcessBuilder(args).redirectErrorStream(true).start()
        proc.inputStream.readBytes()
        val exit = proc.waitFor()
        assertEquals(0, exit, "ffmpeg could not build the test clip")
        assertTrue(out.exists() && out.length() > 0L, "the test clip is empty")
        out.deleteOnExit()
        return out
    }

    @Test
    fun `frames arrive one whole frame at a time`() {
        val clip = makeClip(withAudio = false)
        val proc = startCircleVideo(clip)
        val frameBytes = PLAY_SIZE * PLAY_SIZE * 3
        val buffer = ByteArray(frameBytes)
        val input = DataInputStream(proc.inputStream.buffered(frameBytes * 2))

        var frames = 0
        try {
            while (true) {
                try { input.readFully(buffer) } catch (_: Exception) { break }
                frames++
                if (frames > 200) break    // runaway guard
            }
        } finally {
            proc.destroy()
            clip.delete()
        }

        // 2 seconds at 15fps. A frame or two either way is the encoder's
        // business; a count that is not in this range means the pipe is being
        // read out of alignment, which would show as rolling garbage.
        assertTrue(frames in (seconds * PLAY_FPS - 2)..(seconds * PLAY_FPS + 2),
            "expected about ${seconds * PLAY_FPS} frames, got $frames")
    }

    @Test
    fun `audio decodes to raw PCM of the right length`() {
        val clip = makeClip(withAudio = true)
        val pcm = try { decodeCirclePcm(clip) } finally { clip.delete() }

        assertNotNull(pcm, "no PCM came back from a clip that has a sound track")
        // mono, 16-bit, AUDIO_RATE: two bytes per sample.
        val expected = seconds.toLong() * AUDIO_RATE * 2
        val ratio = pcm.size.toDouble() / expected
        assertTrue(ratio in 0.8..1.2,
            "PCM length ${pcm.size} is not close to the expected $expected")
    }

    @Test
    fun `a silent circle reports no audio instead of failing`() {
        val clip = makeClip(withAudio = false)
        val pcm = try { decodeCirclePcm(clip) } finally { clip.delete() }
        // Playback must fall back to the wall clock rather than throw.
        assertTrue(pcm == null, "a clip with no sound track produced PCM")
    }
}
