package com.subrosa.messenger

import android.content.Context

object ServerManager {

    private const val PREFS_NAME = "server_prefs"
    private const val KEY_SERVERS = "server_list"
    private const val KEY_CURRENT = "current_server"
    private const val KEY_DISCOVERED_PEERS = "discovered_peers"
    private const val KEY_FIXED_MODE = "fixed_server_mode"

    data class Server(
        val host: String,
        val port: Int = 9000,
        val name: String = "",
        val enabled: Boolean = true,
        val path: String = "",
        // One-time access code from a server's QR/link (see
        // docs/ISSUE_backup_identity_hijack.md, "server-side allowlist") — sent
        // with every register() to this server. Harmless once consumed/if the
        // server isn't in protected mode: the server only ever looks at it for
        // this account's very first registration, ignored on every reconnect
        // after. Not required — most servers have none.
        val accessCode: String? = null
    ) {
        fun toWssUrl(): String {

            if (host.contains("://")) {
                return try {
                    val uri = android.net.Uri.parse(host)
                    val h = uri.host?.takeIf { it.isNotEmpty() } ?: host
                    val p = if (uri.port != -1) uri.port else port
                    val rawPath = uri.path?.trim('/') ?: ""
                    val finalPath = rawPath.ifEmpty { path }
                    val scheme = if (uri.scheme == "ws") "ws" else "wss"
                    if (finalPath.isNotEmpty()) "$scheme://$h:$p/$finalPath"
                    else "$scheme://$h:$p"
                } catch (e: Exception) {
                    host
                }
            }
            val suffix = if (path.isNotEmpty()) "/$path" else ""

            if (host == "10.0.2.2" ||
                host == "localhost" ||
                host == "127.0.0.1" ||
                host.startsWith("192.168.") ||
                host.startsWith("10.0.") ||
                host.startsWith("172.16.") ||
                host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"))) {
                return "ws://$host:$port$suffix"
            }

            return if (port == 9000) "wss://$host$suffix" else "wss://$host:$port$suffix"
        }
    }

    fun getServers(context: Context): List<Server> {
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val json = prefs.getString(KEY_SERVERS, null) ?: return getDefaultServers()
        return try {
            val array = org.json.JSONArray(json)
            val servers = (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Server(
                    host       = obj.getString("host"),
                    port       = obj.optInt("port", 443),
                    name       = obj.optString("name", ""),
                    enabled    = obj.optBoolean("enabled", true),
                    path       = obj.optString("path", ""),
                    accessCode = obj.optString("accessCode", null)
                )
            }

            val defaults = getDefaultServers()
            var migrated = servers.map { s ->
                if (s.host == "beacon-app.org" || s.host == "api.beacon-app.org") defaults.first()
                // Self-heal a known-default host that's missing its `path`
                // (e.g. "ws") — found live 2026-09-02: a backup exported
                // before BackupManager started round-tripping `path` (or
                // one still on disk here from before that fix) restores as
                // path="", silently changing the connect URL from
                // ".../ws" to the bare origin, which never upgrades to a
                // WebSocket. Same host, same port, only the missing path —
                // safe to fill in from the current default rather than
                // requiring the user to re-export/re-import.
                else if (s.host == defaults.first().host && s.port == defaults.first().port && s.path.isBlank())
                    s.copy(path = defaults.first().path)
                else s
            }.toMutableList()

            // Was: re-add the Tor entry to every stored list that lacked
            // it, which made deleting it in the UI impossible. Now the
            // opposite — it is removed, because it points at nothing.
            migrated.removeAll { it.host == DEAD_ONION_HOST }

            // Move installs onto the pinnable name (2026-11-29). The old
            // proxied entry is disabled, not removed: failover only considers
            // enabled entries, so this cannot silently downgrade a pinned
            // connection to an unpinned one, and it stays switchable by hand.
            // Appended rather than inserted, so no stored index shifts.
            for (i in migrated.indices) {
                if (migrated[i].host == LEGACY_PROXIED_HOST && migrated[i].enabled) {
                    migrated[i] = migrated[i].copy(enabled = false)
                }
            }
            if (migrated.none { it.host == MAIN_SERVER_HOST }) {
                migrated.add(defaults.first())
            }
            if (migrated != servers) saveServers(context, migrated)
            migrated
        } catch (e: Exception) {
            getDefaultServers()
        }
    }

    fun saveServers(context: Context, servers: List<Server>) {
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val array = org.json.JSONArray()
        servers.forEach { server ->
            array.put(org.json.JSONObject().apply {
                put("host", server.host)
                put("port", server.port)
                put("name", server.name)
                put("enabled", server.enabled)
                put("path", server.path)
                if (server.accessCode != null) put("accessCode", server.accessCode)
            })
        }
        prefs.edit().putString(KEY_SERVERS, array.toString()).apply()
    }

    fun isFixedMode(context: Context): Boolean =
        EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME).getBoolean(KEY_FIXED_MODE, false)

    fun setFixedMode(context: Context, fixed: Boolean) {
        EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME).edit()
            .putBoolean(KEY_FIXED_MODE, fixed)
            .putInt(KEY_CURRENT, 0)
            .apply()
    }

    fun getCurrentServer(context: Context): Server? {
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val servers = if (isFixedMode(context)) {
            getServers(context).filter { it.enabled }
        } else {
            getAllKnownServers(context).filter { it.enabled }
        }
        val index = prefs.getInt(KEY_CURRENT, 0)
        return servers.getOrNull(index)
    }

    fun switchToNext(context: Context): Server? {
        if (isFixedMode(context)) return getCurrentServer(context)
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val servers = getAllKnownServers(context).filter { it.enabled }
        if (servers.isEmpty()) return null
        val current = prefs.getInt(KEY_CURRENT, 0)
        val next = (current + 1) % servers.size
        prefs.edit().putInt(KEY_CURRENT, next).apply()
        return servers[next]
    }

    /** Host of the project's own server. Its display name is deliberately left
     *  empty here and resolved through AppStrings at render time: a name baked
     *  in at construction gets PERSISTED into encrypted prefs in whatever
     *  language was current, and then survives every later language switch.
     *  That is exactly what happened — "Основной сервер" showed up in the
     *  English build (found 2026-11-11 while taking store screenshots). */
    const val MAIN_SERVER_HOST = "direct.subrosamessenger.com"

    /** The Cloudflare-proxied name this used to be. Kept only so installs
     *  that already hold it can be moved off it: its certificate is
     *  Cloudflare's and cannot be pinned (NetworkConfig.SERVER_HOSTNAME says
     *  why). It is DISABLED rather than deleted — a disabled entry is skipped
     *  by failover, so nothing can silently fall back from the pinned name to
     *  an unpinned one, while someone who needs it can still switch to it by
     *  hand instead of typing a hostname from memory. */
    const val LEGACY_PROXIED_HOST = "api.subrosamessenger.com"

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

    // 443, not 8443: 8443 was forced by Cloudflare, which only proxies a
    // fixed set of HTTPS ports. This name bypasses Cloudflare, so the port is
    // free again, and 443 is the one restrictive networks are least likely to
    // block. On the server it needs nothing new — 443 already reaches the
    // nginx stream demuxer whose default route is the local https server.
    private fun getDefaultServers() = listOf(
        Server(MAIN_SERVER_HOST, 443, "", true, "ws")
    )

    fun addServer(context: Context, server: Server) {
        val servers = getServers(context).toMutableList()
        servers.add(server)
        saveServers(context, servers)
    }

    fun removeServer(context: Context, index: Int) {
        val servers = getServers(context).toMutableList()
        if (index in servers.indices) {
            servers.removeAt(index)
            saveServers(context, servers)
        }
    }

    fun getDiscoveredPeers(context: Context): List<Server> {
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val json = prefs.getString(KEY_DISCOVERED_PEERS, null) ?: return emptyList()
        return try {
            val array = org.json.JSONArray(json)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Server(
                    host    = obj.getString("host"),
                    port    = obj.optInt("port", 443),
                    name    = obj.optString("name", ""),
                    enabled = obj.optBoolean("enabled", true),
                    path    = obj.optString("path", "")
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun saveDiscoveredPeers(context: Context, peers: List<Server>) {
        val prefs = EncryptedStorage.getEncryptedPrefs(context, PREFS_NAME)
        val array = org.json.JSONArray()
        peers.forEach { s ->
            array.put(org.json.JSONObject().apply {
                put("host", s.host)
                put("port", s.port)
                put("name", s.name)
                put("enabled", s.enabled)
                put("path", s.path)
            })
        }
        prefs.edit().putString(KEY_DISCOVERED_PEERS, array.toString()).apply()
    }

    fun addDiscoveredPeer(context: Context, url: String) {
        val server = serverFromUrl(url) ?: return
        val peers = getDiscoveredPeers(context).toMutableList()
        val key = "${server.host}:${server.port}/${server.path}"
        if (peers.none { "${it.host}:${it.port}/${it.path}" == key }) {
            peers.add(server)
            saveDiscoveredPeers(context, peers)
        }
    }

    fun getAllKnownServers(context: Context): List<Server> {
        val manual = getServers(context)
        val discovered = getDiscoveredPeers(context)
        val manualKeys = manual.map { "${it.host}:${it.port}/${it.path}" }.toSet()
        val newPeers = discovered.filter { "${it.host}:${it.port}/${it.path}" !in manualKeys }
        return manual + newPeers
    }

    private fun serverFromUrl(url: String): Server? {
        return try {
            val uri = android.net.Uri.parse(url)
            val host = uri.host?.takeIf { it.isNotEmpty() } ?: return null
            val port = if (uri.port != -1) uri.port else 443
            val path = uri.path?.trim('/') ?: ""

            Server(host = url, port = port, name = "$host (peer)", enabled = true, path = path)
        } catch (e: Exception) { null }
    }
}
