package com.subrosa.desktop

import org.json.JSONArray
import org.json.JSONObject

/**
 * Desktop port of Android's ServerManager (app/src/main/java/com/example/
 * test/ServerManager.kt) — a saved list of servers instead of the single
 * "server_url"/"server_access_code" pair ServerSettingsDialog used to be
 * limited to. Deliberately narrower than Android: no auto-federation/
 * switch-on-failure (WebSocketClient only ever holds one live connection
 * and retries the SAME url with backoff — see scheduleReconnect()), no
 * QR scan/discovered-peers (no camera-capture flow on desktop). Selecting
 * an entry just writes the same "server_url"/"server_access_code" keys
 * WebSocketClient already reads fresh on every connect() call, so no
 * further wiring is needed there.
 */
object ServerManager {
    private const val KEY_SERVERS = "server_list"
    private const val KEY_CURRENT_INDEX = "server_current_index"

    data class Server(
        val host: String,
        val port: Int = 8443,
        val name: String = "",
        val enabled: Boolean = true,
        val path: String = "",
        val accessCode: String? = null
    ) {
        fun toWssUrl(): String {
            if (host.contains("://")) return host
            val suffix = if (path.isNotEmpty()) "/$path" else ""
            return if (port == 443) "wss://$host$suffix" else "wss://$host:$port$suffix"
        }
    }

    /** The Tor entry that used to live here is gone. The hidden service was
     *  lost when the origin host was rebuilt on 2026-11-19 and never
     *  recreated: checked on the server 2026-11-29 — `tor` is inactive,
     *  there is no HiddenServiceDir in torrc and no hostname file under
     *  /var/lib/tor. The address was still shipped as an ENABLED server, so
     *  failover could rotate onto it and then sit there connecting to
     *  nothing (with Tor off the connect call returns immediately and
     *  silently). Shipping an address that resolves to nobody is also a
     *  standing invitation: whoever registers that onion key next would be
     *  handed every client that rotates to it. DEAD_ONION_HOST below strips
     *  it from installs that already persisted it. */
    /** One-time cleanup of the dead Tor address (see getDefaultServers).
     *  Matched on the host alone, so it also catches the entry however its
     *  port/path were stored. */
    private const val DEAD_ONION_HOST = "ws://amqvpheooju3fg7tafxkmf73c3vg4xg7nycelepiie6jdjzbsqrvrcqd.onion"

    /** Host of the project's own server. Its display name is deliberately
     *  left empty and resolved through Strings at render time: a name baked
     *  in here gets PERSISTED in whatever language was current and then
     *  survives every later language switch. Android fixed this on
     *  2026-11-11 after "Основной сервер" turned up in the English build;
     *  desktop still had the literal. */
    const val MAIN_SERVER_HOST = "direct.subrosamessenger.com"

    /** The Cloudflare-proxied name this used to be, kept only to move
     *  installs off it. Its certificate is Cloudflare's and cannot be pinned
     *  (NetworkConfig.SERVER_HOSTNAME says why). Disabled rather than
     *  deleted, so it stays switchable by hand without being chosen
     *  automatically. */
    const val LEGACY_PROXIED_HOST = "api.subrosamessenger.com"

    // 443, not 8443: 8443 was forced by Cloudflare, which proxies only a
    // fixed set of HTTPS ports. This name bypasses Cloudflare, so the port is
    // free again, and 443 is the least likely to be blocked.
    private fun getDefaultServers() = listOf(
        Server(MAIN_SERVER_HOST, 443, "", true, "ws")
    )

    /** The URL every connect actually uses, with the move onto the pinnable
     *  name applied in place, once.
     *
     *  It lives here rather than in getServers() because getServers() is
     *  called by the server-settings dialog and nothing else — a migration
     *  there would not run until the user happened to open that dialog, while
     *  doConnect() reads the stored "server_url" key straight out of storage
     *  and would have gone on using the old proxied name indefinitely. */
    fun activeServerUrl(fallback: String): String {
        val stored = DesktopStorage.get(KEY_SERVERS_URL_COMPAT) ?: return fallback
        if (!stored.contains(LEGACY_PROXIED_HOST)) return stored
        DesktopStorage.put(KEY_SERVERS_URL_COMPAT, fallback)
        getServers()   // brings the saved list along with the active URL
        return fallback
    }

    /** First read after this list-based manager replaces the old single-
     *  field ServerSettingsDialog — if that field already holds a custom
     *  (non-default) URL, preserve it as a manual entry instead of silently
     *  reverting an already-configured install back to the main server. */
    private fun migrateLegacySingleServer(): List<Server> {
        val defaults = getDefaultServers()
        val legacyUrl = DesktopStorage.get(KEY_SERVERS_URL_COMPAT)
        val alreadyDefault = legacyUrl == null || defaults.any { it.toWssUrl() == legacyUrl }
        if (alreadyDefault) {
            saveServers(defaults)
            return defaults
        }
        val legacyCode = DesktopStorage.get(KEY_SERVERS_ACCESS_CODE_COMPAT)
        val custom = Server(host = legacyUrl!!, name = "Свой сервер", accessCode = legacyCode)
        val servers = defaults + custom
        saveServers(servers)
        DesktopStorage.putInt(KEY_CURRENT_INDEX, servers.size - 1)
        return servers
    }

    fun getServers(): List<Server> {
        val json = DesktopStorage.get(KEY_SERVERS) ?: return migrateLegacySingleServer()
        return try {
            val array = JSONArray(json)
            val stored = (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Server(
                    host       = obj.getString("host"),
                    port       = obj.optInt("port", 8443),
                    name       = obj.optString("name", ""),
                    enabled    = obj.optBoolean("enabled", true),
                    path       = obj.optString("path", ""),
                    accessCode = obj.optString("accessCode", null).takeIf { !it.isNullOrBlank() }
                )
            }
            // Strip the dead Tor address from installs that already hold it,
            // and drop a persisted Russian display name for the main server
            // so it renders in the current language (see getDefaultServers).
            var cleaned = stored
                .filterNot { it.host == DEAD_ONION_HOST }
                .map { if (it.host == MAIN_SERVER_HOST) it.copy(name = "") else it }
                // Disabled, not removed: a disabled entry is never chosen on
                // its own, so a pinned connection cannot quietly become an
                // unpinned one, and it is still there to switch to by hand.
                .map { if (it.host == LEGACY_PROXIED_HOST) it.copy(enabled = false) else it }
            if (cleaned.none { it.host == MAIN_SERVER_HOST }) {
                cleaned = cleaned + getDefaultServers()
            }
            if (cleaned != stored) saveServers(cleaned)
            cleaned
        } catch (e: Exception) {
            getDefaultServers()
        }
    }

    fun saveServers(servers: List<Server>) {
        val array = JSONArray()
        servers.forEach { server ->
            array.put(JSONObject().apply {
                put("host", server.host)
                put("port", server.port)
                put("name", server.name)
                put("enabled", server.enabled)
                put("path", server.path)
                if (server.accessCode != null) put("accessCode", server.accessCode)
            })
        }
        DesktopStorage.put(KEY_SERVERS, array.toString())
    }

    fun addServer(server: Server) {
        val servers = getServers().toMutableList()
        servers.add(server)
        saveServers(servers)
    }

    fun removeServer(index: Int) {
        val servers = getServers().toMutableList()
        if (index in servers.indices) {
            servers.removeAt(index)
            saveServers(servers)
        }
    }

    /** Index into getServers() of the currently-selected entry, or 0 if
     *  none has been explicitly picked yet (defaults to the first/main
     *  server, matching WebSocketClient's own NetworkConfig.DEFAULT_WS_URL
     *  fallback). */
    fun getCurrentIndex(): Int = DesktopStorage.getInt(KEY_CURRENT_INDEX, 0)

    /** Selects [index] as active AND writes "server_url"/"server_access_code"
     *  — the keys WebSocketClient.doConnect()/doConnectAnonChannel() already
     *  read fresh on every connect() attempt, same as the old single-field
     *  dialog did. Takes effect on the next connect() call. */
    fun selectServer(index: Int) {
        val servers = getServers()
        val server = servers.getOrNull(index) ?: return
        DesktopStorage.putInt(KEY_CURRENT_INDEX, index)
        DesktopStorage.put(KEY_SERVERS_URL_COMPAT, server.toWssUrl())
        val code = server.accessCode
        if (!code.isNullOrBlank()) DesktopStorage.put(KEY_SERVERS_ACCESS_CODE_COMPAT, code)
        else DesktopStorage.remove(KEY_SERVERS_ACCESS_CODE_COMPAT)
    }

    // Same keys as the pre-existing single-field ServerSettingsDialog / what
    // WebSocketClient reads — kept here as named constants instead of
    // repeating the literal strings at each call site.
    private const val KEY_SERVERS_URL_COMPAT = "server_url"
    private const val KEY_SERVERS_ACCESS_CODE_COMPAT = "server_access_code"
}
