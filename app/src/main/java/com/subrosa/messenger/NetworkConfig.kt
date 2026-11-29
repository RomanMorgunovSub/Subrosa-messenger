package com.subrosa.messenger

object NetworkConfig {

    /** The un-proxied name, not api.subrosamessenger.com, and the difference
     *  is the whole reason pinning can exist at all.
     *
     *  api.subrosamessenger.com is proxied by Cloudflare, which terminates
     *  the client TLS and presents its OWN certificate — measured 2026-11-29:
     *  CN=subrosamessenger.com issued by Google Trust Services, rotated on
     *  Cloudflare's schedule without notice. A pin on that is a scheduled
     *  lockout of every installed copy, and the origin's own key is not
     *  pinnable either because no client ever sees it. direct.* is a grey-
     *  clouded A record to the origin, so what arrives is the origin's own
     *  Let's Encrypt certificate (verified from outside the host: the key on
     *  the wire hashes to CERT_PINS[0] on both 443 and 8443).
     *
     *  The cost, accepted deliberately: the origin IP is blocked from Russia
     *  (proven 2026-11-05 from the nginx stream log — TCP completes, then
     *  every payload byte is dropped), and the Cloudflare path was what
     *  worked around it. Russian users are expected to run their own node,
     *  which is what this messenger is for. Nothing about this hostname
     *  constrains a self-hosted server: a user-added entry is simply not
     *  pinned, because pinning is per-hostname. */
    const val SERVER_HOSTNAME = "direct.subrosamessenger.com"

    /**
     * SPKI pins for [SERVER_HOSTNAME], injected at build time from the
     * `SUBROSA_CERT_PINS` property, which now DEFAULTS to the project's real
     * pins rather than to nothing — see the pinning block in
     * `app/build.gradle.kts` for why they are committed.
     *
     * Empty is a legitimate value in a debug build (localhost, the emulator
     * host, a test server) and an impossible one in a release build: the
     * Gradle task-graph check fails `assembleRelease` outright rather than let
     * an unpinned release ship.
     *
     * This replaced `const val CERT_PIN = ""`, which left the pinning branch
     * in `MessengerService.buildHttpClient()` permanently unreachable while
     * the surrounding code — and a second, never-called pinning implementation
     * in a file now deleted — read as though pinning were in force. See
     * docs/KNOWN_SECURITY_ISSUES.md, S9-1.
     */
    val CERT_PINS: List<String> =
        BuildConfig.CERT_PINS.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    val isPinningActive: Boolean get() = CERT_PINS.isNotEmpty() && SERVER_HOSTNAME.isNotEmpty()

    /** The project's own coturn, not stun.l.google.com, which every call
     *  queried until 2026-11-29: Google learned the public IP of every
     *  caller, and it did so in the DEFAULT state, with "hide my IP during
     *  calls" off — exactly the disclosure that toggle exists to prevent.
     *  coturn binds UDP and TCP on its single listening port, so STUN is
     *  served by the same endpoint as TURN and costs no extra port.
     *
     *  What this moves rather than removes: the project's own server now
     *  sees the caller's address at call setup, where it previously never
     *  saw a client address at all (client WebSocket traffic arrives via
     *  Cloudflare and nginx strips X-Real-IP — KL-30). STUN and TURN cannot
     *  go through Cloudflare, so turn.subrosamessenger.com is a direct A
     *  record to the origin. coturn runs with log-file=/dev/null, so the
     *  address is seen and not recorded — but "not recorded" is a promise
     *  about this operator's configuration, not a property of the protocol. */
    const val STUN_URL = "stun:turn.subrosamessenger.com:4433"

    /** UDP first, TCP second, one credential for both.
     *
     *  UDP is what makes a relayed video call watchable; relaying video over
     *  TCP was the only option before and it is a poor one. The TCP entry
     *  stays as the fallback that survives a network blocking outbound UDP,
     *  and because it is the only URL every client released before this
     *  change knows. */
    val TURN_URLS = listOf(
        "turn:turn.subrosamessenger.com:4433",
        "turn:turn.subrosamessenger.com:4433?transport=tcp"
    )

    object TurnCredentials {
        @Volatile var username: String = ""
        @Volatile var password: String = ""

        fun isAvailable() = username.isNotEmpty() && password.isNotEmpty()

        fun clear() {
            username = ""
            password = ""
        }
    }
}
