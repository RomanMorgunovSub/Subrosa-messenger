package com.subrosa.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Covers the generator ported from Android on 2026-11-26.
 *
 * `generate()` is driven straight from a hand-built Session, never through
 * `threads()`: the public path reads UserStorage, which resolves its data
 * directory from the environment with no injectable seam, so calling it in a
 * test would mint a decoy seed inside the developer's own live profile.
 */
class DecoyDataTest {

    private fun seed(b: Int) = ByteArray(32) { (it + b).toByte() }

    private fun session(seedByte: Int, anchor: Long) = DecoyData.Session(
        seed = seed(seedByte),
        anchor = anchor,
        honeyFileName = "",
        sent = HashMap(),
        hidden = mutableSetOf()
    )

    private val anchor = 1_764_000_000_000L   // fixed point in time, 2025-11-24

    @Test
    fun `generates a plausible inbox`() {
        val threads = DecoyData.generate(session(1, anchor)).threads

        assertTrue(threads.size in 6..8, "thread count was ${threads.size}")
        threads.forEach { t ->
            assertTrue(t.name.isNotBlank(), "a thread had no name")
            assertTrue(t.messages.isNotEmpty(), "thread '${t.name}' had no messages")
            assertTrue(t.messages.all { it.text.isNotBlank() }, "thread '${t.name}' had an empty message")
            // No unsubstituted template slot may survive into the output — a
            // literal "{company}" in the decoy gives it away instantly.
            assertTrue(t.messages.none { it.text.contains('{') || it.text.contains('}') },
                "thread '${t.name}' leaked a template slot")
            // Timestamps run forwards and never into the future.
            val times = t.messages.map { it.timestamp }
            assertEquals(times.sorted(), times, "thread '${t.name}' is out of order")
            assertTrue(times.all { it <= anchor }, "thread '${t.name}' has a message after 'now'")
        }
        // A working inbox has something unread in it; a generated one that
        // never does is itself a tell.
        assertTrue(threads.any { it.unreadCount > 0 }, "nothing was unread anywhere")
    }

    @Test
    fun `same seed gives the same inbox`() {
        val a = DecoyData.generate(session(1, anchor)).threads
        val b = DecoyData.generate(session(1, anchor)).threads
        assertEquals(a.map { it.id }, b.map { it.id })
        assertEquals(a.map { it.name }, b.map { it.name })
        assertEquals(
            a.flatMap { t -> t.messages.map { it.text } },
            b.flatMap { t -> t.messages.map { it.text } }
        )
    }

    @Test
    fun `different seeds give different inboxes`() {
        val a = DecoyData.generate(session(1, anchor)).threads
        val b = DecoyData.generate(session(99, anchor)).threads
        // The point of seeding per install: two machines must not show the
        // same inbox, or anyone who has seen one recognises the other.
        assertNotEquals(a.map { it.id }, b.map { it.id })
        assertNotEquals(
            a.flatMap { t -> t.messages.map { it.text } },
            b.flatMap { t -> t.messages.map { it.text } }
        )
    }

    @Test
    fun `hidden threads stay deleted`() {
        val s = session(1, anchor)
        val first = DecoyData.generate(s).threads.first()
        val afterDelete = DecoyData.generate(
            DecoyData.Session(
                seed = s.seed, anchor = s.anchor, honeyFileName = "",
                sent = HashMap(), hidden = mutableSetOf(first.id)
            )
        ).threads
        assertTrue(afterDelete.none { it.id == first.id }, "a deleted thread came back")
    }

    @Test
    fun `typed messages are appended to their thread`() {
        val s = session(1, anchor)
        val target = DecoyData.generate(s).threads.first()
        val sent = HashMap<String, MutableList<DecoyData.Sent>>()
        sent[target.id] = mutableListOf(DecoyData.Sent("typed by whoever holds the machine", anchor))
        val after = DecoyData.generate(
            DecoyData.Session(
                seed = s.seed, anchor = s.anchor, honeyFileName = "",
                sent = sent, hidden = mutableSetOf()
            )
        ).threads.first { it.id == target.id }

        val last = after.messages.last()
        assertEquals("typed by whoever holds the machine", last.text)
        assertTrue(last.isOwn, "a typed message came back as incoming")
    }

    @Test
    fun `no thread carries an attachment on desktop`() {
        // There is no canary-blob store here (HoneyTokenManager was not
        // ported), so the honey path must stay inert rather than produce a
        // message pointing at a file that does not exist.
        val threads = DecoyData.generate(session(7, anchor)).threads
        assertTrue(threads.flatMap { it.messages }.all { it.filePath == null },
            "a decoy message pointed at an attachment desktop cannot produce")
    }
}
