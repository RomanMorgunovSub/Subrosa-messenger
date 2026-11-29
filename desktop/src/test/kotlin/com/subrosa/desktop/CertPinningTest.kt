package com.subrosa.desktop

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Certificate pinning was written, wired and inert for months: CERT_PIN was
 * "" and the branch that uses it never ran, while the code around it read as
 * though pinning were in force (KNOWN_SECURITY_ISSUES.md, S9-1 / S12-1).
 * Nothing in the build could notice, because an unpinned client connects
 * perfectly well.
 *
 * These two tests are the thing that would have noticed, and the thing that
 * will notice the next failure mode, which is worse: the pin is the hash of
 * the server's public KEY, so if that key is ever replaced — certbot renewing
 * without --reuse-key, a host rebuilt from a fresh certificate — every
 * installed copy stops connecting and cannot be fixed remotely, because the
 * pin is inside the shipped binary. A red test here is that same event caught
 * before a release instead of after it.
 *
 * They talk to the real server on purpose. A mock server would only prove
 * that OkHttp pins what it is told to pin; what needs proving is that the
 * values this repository ships match the key that host actually serves.
 *
 * Offline is not a failure: both tests skip if the host cannot be reached at
 * all. A pin MISMATCH is never treated as unreachable.
 */
class CertPinningTest {

    private val url = "https://${NetworkConfig.SERVER_HOSTNAME}/ws"

    private fun client(pins: List<String>) = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .certificatePinner(
            CertificatePinner.Builder().apply {
                pins.forEach { add(NetworkConfig.SERVER_HOSTNAME, it) }
            }.build()
        )
        .build()

    /** A plain GET on the WebSocket endpoint is answered (426 / 400 / 404 —
     *  the status is irrelevant). All that matters is whether the TLS
     *  handshake completed, which is where pinning applies. */
    private fun handshake(pins: List<String>): Result<Int> = runCatching {
        client(pins).newCall(Request.Builder().url(url).build()).execute().use { it.code }
    }

    @Test
    fun `the pins this build ships accept the live server`() {
        assertTrue(
            NetworkConfig.CERT_PINS.size >= 2,
            "ship at least two pins: with one, losing that key is a permanent " +
                "outage for every install"
        )

        val result = handshake(NetworkConfig.CERT_PINS)
        result.fold(
            onSuccess = { code -> assertTrue(code in 100..599, "nonsense status $code") },
            onFailure = { e ->
                if (e is SSLPeerUnverifiedException) {
                    fail(
                        "PIN MISMATCH against ${NetworkConfig.SERVER_HOSTNAME}. The " +
                            "server's key is not one of the pins in this build, so " +
                            "every copy built from it would be unable to connect. " +
                            "Check that certbot still has reuse_key for this " +
                            "certificate. OkHttp reports both sides:\n${e.message}"
                    )
                }
                // Anything else — no DNS, no route, timeout — is this machine,
                // not the pins.
                println("skipped: ${NetworkConfig.SERVER_HOSTNAME} unreachable (${e::class.simpleName}: ${e.message})")
            }
        )
    }

    @Test
    fun `a wrong pin is actually rejected`() {
        // Well-formed and deliberately not the server's: sha256 of nothing.
        // Without this test, a build in which pinning had quietly stopped
        // being applied would pass the test above just as happily.
        val bogus = listOf("sha256/47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU=")
        val result = handshake(bogus)
        result.fold(
            onSuccess = {
                fail(
                    "a connection to ${NetworkConfig.SERVER_HOSTNAME} succeeded with " +
                        "a pin that cannot match — pinning is not being enforced"
                )
            },
            onFailure = { e ->
                when (e) {
                    is SSLPeerUnverifiedException -> Unit  // exactly right
                    is IOException ->
                        println("skipped: ${NetworkConfig.SERVER_HOSTNAME} unreachable (${e::class.simpleName}: ${e.message})")
                    else -> throw e
                }
            }
        )
    }
}
