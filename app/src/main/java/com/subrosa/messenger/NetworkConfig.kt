package com.subrosa.messenger

object NetworkConfig {

    const val SERVER_HOSTNAME = "api.subrosamessenger.com"

    /**
     * SPKI pins for [SERVER_HOSTNAME], injected at build time from the
     * `SUBROSA_CERT_PINS` property — see the pinning block in
     * `app/build.gradle.kts` for how to compute one and why they are not in
     * this repository.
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
