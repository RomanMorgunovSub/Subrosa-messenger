package com.subrosa.desktop

import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.security.*
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// ─── Result model ─────────────────────────────────────────────────────────────

enum class DiagStatus { OK, FAIL, WARN, INFO }

data class DiagResult(val status: DiagStatus, val message: String)

// ─── Startup enforcement ──────────────────────────────────────────────────────

/**
 * Called at app startup. If "exit on debugger" is enabled in settings and a
 * JDWP agent or Frida is detected, the process is terminated immediately via
 * Runtime.halt() (bypasses shutdown hooks to prevent debugger from catching it).
 */
fun enforceOnStartup() {
    if (!UserStorage.getExitOnDebugger()) return

    // Check JDWP (Java debugger protocol)
    val jvmArgs = java.lang.management.ManagementFactory.getRuntimeMXBean().inputArguments
    if (jvmArgs.any { "-Xdebug" in it || "jdwp" in it.lowercase() }) {
        DesktopLog.d("SecurityDiagnostics") { "SECURITY: JDWP debugger detected — forcing exit" }
        Runtime.getRuntime().halt(1)
    }

    // Check Frida (default port 27042)
    try {
        java.net.Socket().use { s ->
            s.connect(java.net.InetSocketAddress("127.0.0.1", 27042), 300)
        }
        DesktopLog.d("SecurityDiagnostics") { "SECURITY: Frida detected (port 27042) — forcing exit" }
        Runtime.getRuntime().halt(1)
    } catch (_: Exception) { /* no Frida — continue */ }
}

// ─── Entry point ──────────────────────────────────────────────────────────────

fun runSecurityDiagnostics(s: Strings): List<DiagResult> {
    val out = mutableListOf<DiagResult>()

    // ── Section: Платформа ────────────────────────────────────────────────────
    out += DiagResult(DiagStatus.INFO, s.diagSectionPlatform)
    out += checkDebugAgent(s)
    out += checkSystemProxy(s)
    out += checkFridaPort(s)
    // Portable subset of Android's IntrusionDetector.scan() — proxy is
    // already covered by checkSystemProxy() above; ADB/developer-options
    // have no desktop equivalent and are skipped. VPN detection below is a
    // best-effort heuristic (network-interface naming), not as reliable as
    // Android's ConnectivityManager transport-capability check.
    out += checkVpnHeuristic(s)

    // ── Section: Криптография ─────────────────────────────────────────────────
    out += DiagResult(DiagStatus.INFO, s.diagSectionCrypto)
    out += checkKeyPairInitialized(s)
    out += checkKeyRegenerationProtection(s)
    out += checkKeyStorageIntegrity(s)
    out += checkKeyDeletionAndRecovery(s)
    out += checkSignVerifyRoundTrip(s)
    out += checkSignatureForgeryRejected(s)
    out += checkAesGcmRoundTrip(s)
    out += checkGcmTamperDetection(s)
    out += checkIVUniqueness(s)
    out += checkEcdhSymmetry(s)
    out += checkInvalidCurveAttackProtection(s)
    out += checkEcdhPublicKeyFormat(s)
    out += checkMlKemRoundTrip(s)
    out += checkHybridKdfConsistency(s)
    out += checkSelfEncryptRoundTrip(s)
    out += checkGarbageDecryptRejected(s)
    out += checkPaddingObscuresLength(s)
    out += checkGroupKeyGenerationAndDistribution(s)
    out += checkGroupMessageEncryption(s)

    // ── Section: X3DH-сессии (двусторонний тест) ──────────────────────────────
    // A genuine two-party handshake in one process, via two throwaway
    // identities (never this device's real one) + SessionKeyManager's
    // identityOverride param. This device's real identity can't play both
    // "Alice" and "Bob" here: dh1/dh2 always sign/DH against this device's
    // one real identity regardless of role, and receiveSession() requires
    // contactId == fingerprint(the identity actually used) — so both
    // roles' contactId would collapse onto the same value and
    // receiveSession() would either clobber initiateSession()'s
    // sessions[] entry for it, or throw an identity-mismatch
    // SecurityException, depending on which label was used. identityOverride
    // (added together with these tests) sidesteps this by letting the two
    // throwaway identities actually sign/DH as themselves. SPK/PQ prekeys
    // are still this device's own real current ones — receiveSession()
    // always resolves those via spk_id against the local SPK/PQ store, no
    // override exists for that half, and it's fine: SPK/PQ public keys are
    // bundle material that's already public in a real handshake too.
    out += checkX3dhSessionRoundTrip(s)
    out += checkOutOfOrderDelivery(s)
    out += checkSessionIsolation(s)
    out += checkReplayAttackRejected(s)

    // ── Section: Хранилище ────────────────────────────────────────────────────
    out += DiagResult(DiagStatus.INFO, s.diagSectionStorage)
    out += checkSmkStatus(s)
    out += checkBinaryIntegrity(s)
    out += checkSecureDeletion(s)

    // ── Section: Среда выполнения ─────────────────────────────────────────────
    out += DiagResult(DiagStatus.INFO, s.diagSectionRuntime)
    out += checkSwapProtection(s)
    out += checkScreenCapture(s)
    out += checkKeyloggerProtection(s)
    out += checkSandboxing(s)

    return out
}

// ─── Platform checks ──────────────────────────────────────────────────────────

private fun checkDebugAgent(s: Strings): DiagResult {
    val args = java.lang.management.ManagementFactory.getRuntimeMXBean().inputArguments
    val attached = args.any { "-Xdebug" in it || "jdwp" in it.lowercase() }
    return if (attached)
        DiagResult(DiagStatus.WARN, s.diagJdwpAttached)
    else
        DiagResult(DiagStatus.OK,   s.diagJdwpNone)
}

private fun checkSystemProxy(s: Strings): DiagResult {
    val host = System.getProperty("http.proxyHost")
        ?: System.getProperty("https.proxyHost")
    return if (host != null)
        DiagResult(DiagStatus.WARN, s.diagProxyDetected(host))
    else
        DiagResult(DiagStatus.OK,   s.diagProxyNone)
}

private fun checkFridaPort(s: Strings): DiagResult {
    return try {
        Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", 27042), 200) }
        DiagResult(DiagStatus.WARN, s.diagFridaOpen)
    } catch (_: Exception) {
        DiagResult(DiagStatus.OK, s.diagFridaClosed)
    }
}

/** Best-effort VPN presence check — ported from Android's IntrusionDetector.
 *  isVPNActive(), which uses ConnectivityManager's TRANSPORT_VPN capability
 *  (no desktop equivalent). Falls back to recognizing common VPN adapter
 *  naming conventions across the three platforms — not authoritative (a lot
 *  of legitimate VPN software this won't catch, and a renamed adapter would
 *  slip through), just a coarse signal like the rest of this section. */
private fun checkVpnHeuristic(s: Strings): DiagResult {
    return try {
        // Only interfaces that are actually CARRYING traffic are considered:
        // up, not loopback, and holding a routable (non-loopback, non-link-
        // local) address. Measured on Windows 11, 2026-11-23: matching bare
        // display names alone produced 22 hits on one machine with no VPN
        // running — every NDIS filter binding of an adapter appears as its
        // own pseudo-interface ("TAP-Windows Adapter V9-QoS Packet
        // Scheduler-0000", …), and a long-uninstalled OpenVPN/IVPN TAP
        // driver still enumerates. All of those are down and address-less,
        // so the three conditions below drop them; `WAN Miniport (PPPOE)`,
        // present on every Windows install and matching "ppp", goes with
        // them. Teredo is excluded by name: it matches "tun", is up and
        // addressed on a stock Windows install, and is Microsoft's IPv6
        // transition adapter, not a VPN.
        val names = java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { ni ->
                ni.isUp && !ni.isLoopback && ni.interfaceAddresses.any { ia ->
                    ia.address?.let { !it.isLoopbackAddress && !it.isLinkLocalAddress } == true
                }
            }
            .mapNotNull { it.displayName ?: it.name }
        val vpnMarkers = listOf("tun", "tap", "ppp", "wireguard", "wg", "nordlynx", "vpn", "utun")
        val notVpn = listOf("teredo")
        val hit = names.firstOrNull { name ->
            val n = name.lowercase()
            notVpn.none { ex -> n.contains(ex) } && vpnMarkers.any { marker -> n.contains(marker) }
        }
        if (hit != null)
            DiagResult(DiagStatus.WARN, s.diagVpnActive(hit))
        else
            DiagResult(DiagStatus.OK, s.diagVpnNone)
    } catch (e: Exception) {
        DiagResult(DiagStatus.WARN, s.diagVpnError(e.message.toString()))
    }
}

// ─── Crypto self-tests ────────────────────────────────────────────────────────

private fun checkKeyPairInitialized(s: Strings): DiagResult {
    return try {
        val pub = DesktopCryptoManager.getPublicKeyBase64()
        if (pub.length > 20)
            DiagResult(DiagStatus.OK,   s.diagKeypairLoaded(pub.take(16)))
        else
            DiagResult(DiagStatus.FAIL, s.diagKeypairEmpty)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagKeypairError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 2 (regeneration protection) — CryptoManager.
 *  generateKeyPair() delegates to DesktopKeyStore.getOrCreateECKeyPair(),
 *  which is meant to be idempotent (reuse an existing on-disk keypair
 *  rather than silently overwriting it — if it didn't, every restart or
 *  accidental re-init call would rotate the identity key and orphan every
 *  contact's session). Confirms that by checking the public key is
 *  byte-identical before and after a second generateKeyPair() call. */
private fun checkKeyRegenerationProtection(s: Strings): DiagResult {
    return try {
        if (!CryptoManager.hasKeys()) {
            return DiagResult(DiagStatus.INFO, s.diagRegenNA)
        }
        val before = DesktopCryptoManager.getPublicKeyBase64()
        CryptoManager.generateKeyPair()
        val after = DesktopCryptoManager.getPublicKeyBase64()
        if (before == after)
            DiagResult(DiagStatus.OK, s.diagRegenStable)
        else
            DiagResult(DiagStatus.FAIL, s.diagRegenChanged)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagRegenError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 4 — reads the identity keypair back out of its
 *  actual persistent storage (DesktopKeyStore's PKCS12 file, not through
 *  DesktopCryptoManager's in-memory cache) and confirms it's usable: right
 *  curve, and a fresh sign/verify round trip using the read-back key
 *  objects directly. Read-only — getOrCreateECKeyPair() never mutates an
 *  existing key, so nothing needs restoring afterward. */
private fun checkKeyStorageIntegrity(s: Strings): DiagResult {
    return try {
        val dataDir = DesktopStorage.resolveDataDir()
        val kp = DesktopKeyStore.getOrCreateECKeyPair(dataDir)
        val pub = kp.public
        if (pub !is java.security.interfaces.ECPublicKey) {
            return DiagResult(DiagStatus.FAIL, s.diagKeystoreNotEc)
        }
        val curveOk = pub.params.toString().contains("1.2.840.10045.3.1.7") ||
                      pub.params.toString().contains("secp256r1") ||
                      pub.params.toString().contains("prime256v1")
        val testBytes = "key_pair_consistency_check".toByteArray()
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(kp.private); update(testBytes) }.sign()
        val verified = Signature.getInstance("SHA256withECDSA").apply { initVerify(kp.public); update(testBytes) }.verify(sig)
        when {
            !verified -> DiagResult(DiagStatus.FAIL, s.diagKeystoreMismatch)
            !curveOk  -> DiagResult(DiagStatus.WARN, s.diagKeystoreCurve(pub.params.toString()))
            else      -> DiagResult(DiagStatus.OK, s.diagKeystoreOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagKeystoreError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 3 + NEGATIVE TEST 4 combined — deletes and
 *  regenerates the REAL identity keypair mid-test (capture original bytes,
 *  delete, verify gone, regenerate, verify it's actually different, verify
 *  a message encrypted under the old key can no longer be decrypted under
 *  the new one), then unconditionally restores the original key material
 *  in `finally` so the account's real identity/fingerprint is unchanged
 *  once the test completes — including on exception. DesktopCryptoManager
 *  caches the keypair in memory (unlike CryptoManager, which reads fresh
 *  every call), so reloadKeyPair() at the end is required to resync it
 *  with what's back on disk. */
private fun checkKeyDeletionAndRecovery(s: Strings): DiagResult {
    val dataDir = DesktopStorage.resolveDataDir()
    val original = DesktopKeyStore.getOrCreateECKeyPair(dataDir)
    val originalPriv = original.private.encoded
    val originalPub  = original.public.encoded
    val originalPubB64 = java.util.Base64.getEncoder().encodeToString(originalPub)

    return try {
        val encryptedUnderOld = try {
            val pqPubKey = java.util.Base64.getDecoder().decode(SessionKeyManager.getLocalPrekeyBundle().pqKemPublicKey)
            CryptoManager.encrypt("Subrosa-key-rotation-test", originalPubB64, pqPubKey)
        } catch (_: Exception) { null }

        DesktopKeyStore.deleteECKeyPair(dataDir)
        val goneAfterDelete = !DesktopKeyStore.hasECKeyPair(dataDir)

        val regenerated = DesktopKeyStore.getOrCreateECKeyPair(dataDir)
        val regeneratedPubB64 = java.util.Base64.getEncoder().encodeToString(regenerated.public.encoded)
        val keyActuallyChanged = regeneratedPubB64 != originalPubB64

        val oldMessageStillReadable = if (encryptedUnderOld != null && keyActuallyChanged) {
            try {
                DesktopCryptoManager.reloadKeyPair() // point decrypt() at the just-regenerated key
                CryptoManager.decrypt(encryptedUnderOld)
                true
            } catch (_: Exception) { false }
        } else null

        when {
            !goneAfterDelete -> DiagResult(DiagStatus.FAIL, s.diagDeleteNotRemoved)
            !keyActuallyChanged -> DiagResult(DiagStatus.FAIL, s.diagDeleteSameKey)
            oldMessageStillReadable == true -> DiagResult(DiagStatus.FAIL, s.diagDeleteOldDecrypts)
            else -> DiagResult(DiagStatus.OK, s.diagDeleteOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagDeleteError(e.message.toString()))
    } finally {
        // Unconditional restore — runs even if an assertion/exception above
        // fired partway through, so this device's real identity/fingerprint
        // is back to exactly what it was before the test regardless of outcome.
        try {
            DesktopKeyStore.storeECKeyPair(dataDir, originalPriv, originalPub)
            DesktopCryptoManager.reloadKeyPair()
        } catch (e: Exception) {
            DesktopLog.e("SecurityDiagnostics", "CRITICAL — failed to restore original identity key after test: ${e.message}")
        }
    }
}

private fun checkSignVerifyRoundTrip(s: Strings): DiagResult {
    return try {
        val data = "Subrosa-sign-test-vector".toByteArray()
        val sig  = DesktopCryptoManager.signBase64(data)
        val ok   = DesktopCryptoManager.verifySignature(data, sig)
        if (ok) DiagResult(DiagStatus.OK,   s.diagEcdsaOk)
        else    DiagResult(DiagStatus.FAIL, s.diagEcdsaFail)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagEcdsaError(e.message.toString()))
    }
}

/** Mirrors Android's NEGATIVE TEST 2 (signature forgery) — a signature over
 *  one message must be rejected when checked against a different message,
 *  and a signature from an unrelated keypair must be rejected against our
 *  own public key. Confirms verifySignature() actually discriminates
 *  rather than e.g. always returning true. */
private fun checkSignatureForgeryRejected(s: Strings): DiagResult {
    return try {
        val data = "Subrosa-forgery-test".toByteArray()
        val tampered = "Subrosa-forgery-test-TAMPERED".toByteArray()
        val sig = DesktopCryptoManager.signBase64(data)

        val wrongMessageAccepted = DesktopCryptoManager.verifySignature(tampered, sig)

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val foreignKp = kpg.generateKeyPair()
        val sigInstance = Signature.getInstance("SHA256withECDSA")
        sigInstance.initSign(foreignKp.private)
        sigInstance.update(data)
        val foreignSig = java.util.Base64.getEncoder().encodeToString(sigInstance.sign())
        val foreignKeyAccepted = DesktopCryptoManager.verifySignature(data, foreignSig)

        when {
            wrongMessageAccepted -> DiagResult(DiagStatus.FAIL, s.diagForgeOtherMessage)
            foreignKeyAccepted   -> DiagResult(DiagStatus.FAIL, s.diagForgeOtherKey)
            else -> DiagResult(DiagStatus.OK, s.diagForgeRejected)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagForgeError(e.message.toString()))
    }
}

private fun checkAesGcmRoundTrip(s: Strings): DiagResult {
    return try {
        val key    = SecretKeySpec(
            MessageDigest.getInstance("SHA-256").digest("Subrosa-test-key".toByteArray()), "AES")
        val iv     = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val plain  = "AES-256-GCM encryption check"
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val result = String(cipher.doFinal(ct), Charsets.UTF_8)
        if (result == plain)
            DiagResult(DiagStatus.OK,   s.diagAesOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagAesMismatch)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagAesError(e.message.toString()))
    }
}

private fun checkGcmTamperDetection(s: Strings): DiagResult {
    return try {
        val key    = SecretKeySpec(
            MessageDigest.getInstance("SHA-256").digest("Subrosa-tamper-key".toByteArray()), "AES")
        val iv     = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal("test-data".toByteArray()).also { it[0] = (it[0].toInt() xor 0xAB).toByte() }
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
            DiagResult(DiagStatus.FAIL, s.diagGcmTamperMissed)
        } catch (_: Exception) {
            DiagResult(DiagStatus.OK, s.diagGcmTamperOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagGcmTamperError(e.message.toString()))
    }
}

private fun checkIVUniqueness(s: Strings): DiagResult {
    val ivs = (1..100).map { ByteArray(12).also { SecureRandom().nextBytes(it) } }
    val uniqueCount = ivs.map { it.toList() }.toSet().size
    return if (uniqueCount == 100)
        DiagResult(DiagStatus.OK,   s.diagIvUnique)
    else
        DiagResult(DiagStatus.WARN, s.diagIvDuplicates(uniqueCount))
}

private fun checkEcdhSymmetry(s: Strings): DiagResult {
    return try {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val aliceKp = kpg.generateKeyPair()
        val bobKp   = kpg.generateKeyPair()

        val ka1 = KeyAgreement.getInstance("ECDH")
        ka1.init(aliceKp.private); ka1.doPhase(bobKp.public, true)
        val shared1 = ka1.generateSecret()

        val ka2 = KeyAgreement.getInstance("ECDH")
        ka2.init(bobKp.private); ka2.doPhase(aliceKp.public, true)
        val shared2 = ka2.generateSecret()

        if (shared1.contentEquals(shared2))
            DiagResult(DiagStatus.OK,   s.diagEcdhOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagEcdhMismatch)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagEcdhError(e.message.toString()))
    }
}

private fun checkMlKemRoundTrip(s: Strings): DiagResult {
    return try {
        val kp = PqCrypto.generateKeyPair()
        val encapsulated = PqCrypto.encapsulate(kp.publicKey)
        val recovered = PqCrypto.decapsulate(kp.privateKey, encapsulated.ciphertext)
        if (encapsulated.sharedSecret.contentEquals(recovered))
            DiagResult(DiagStatus.OK, s.diagMlKemOk(encapsulated.sharedSecret.size, encapsulated.ciphertext.size))
        else
            DiagResult(DiagStatus.FAIL, s.diagMlKemMismatch)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagMlKemError(e.message.toString()))
    }
}

private fun checkHybridKdfConsistency(s: Strings): DiagResult {
    // Confirms the hybrid combiner used in X3DH/CryptoManager (classical ECDH
    // secret || ML-KEM secret, fed through HKDF) is deterministic and that
    // flipping either component changes the derived key — i.e. both must be
    // broken to recover the session key, not just one.
    return try {
        fun hkdf(ikm: ByteArray, info: String): ByteArray {
            val mac = javax.crypto.Mac.getInstance("HmacSHA256")
            mac.init(javax.crypto.spec.SecretKeySpec(ByteArray(32), "HmacSHA256"))
            val prk = mac.doFinal(ikm)
            mac.init(javax.crypto.spec.SecretKeySpec(prk, "HmacSHA256"))
            mac.update(info.toByteArray())
            mac.update(0x01.toByte())
            return mac.doFinal().copyOfRange(0, 32)
        }

        val classical = ByteArray(32) { it.toByte() }
        val pqKp = PqCrypto.generateKeyPair()
        val encapsulated = PqCrypto.encapsulate(pqKp.publicKey)
        val pqSecret = PqCrypto.decapsulate(pqKp.privateKey, encapsulated.ciphertext)

        val combined = classical + pqSecret
        val derived1 = hkdf(combined, "SubrosaTestPq")
        val derived2 = hkdf(combined, "SubrosaTestPq")

        val tamperedClassical = classical.copyOf().also { it[0] = (it[0] + 1).toByte() }
        val derivedTampered = hkdf(tamperedClassical + pqSecret, "SubrosaTestPq")

        when {
            !derived1.contentEquals(derived2) ->
                DiagResult(DiagStatus.FAIL, s.diagKdfNondeterministic)
            derived1.contentEquals(derivedTampered) ->
                DiagResult(DiagStatus.FAIL, s.diagKdfInsensitive)
            else ->
                DiagResult(DiagStatus.OK, s.diagKdfOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagKdfError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 5/TEST 8 — the full hybrid encrypt()/decrypt()
 *  path (ephemeral ECDH + ML-KEM encapsulation + AES-GCM), self-addressed
 *  (encrypting to our own public key, same as Android's test does — this
 *  isn't testing peer delivery, just that the round trip through the real
 *  production encrypt/decrypt functions is lossless), rather than the raw
 *  AES-GCM primitive checkAesGcmRoundTrip() above already covers. */
private fun checkSelfEncryptRoundTrip(s: Strings): DiagResult {
    return try {
        val plaintext = "Subrosa self-encrypt round-trip 🔐"
        val pubKey = DesktopCryptoManager.getPublicKeyBase64()
        val pqPubKey = java.util.Base64.getDecoder().decode(SessionKeyManager.getLocalPrekeyBundle().pqKemPublicKey)
        val encrypted = CryptoManager.encrypt(plaintext, pubKey, pqPubKey)
        val decrypted = CryptoManager.decrypt(encrypted)
        if (decrypted == plaintext)
            DiagResult(DiagStatus.OK, s.diagHybridOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagHybridMismatch)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagHybridError(e.message.toString()))
    }
}

/** Mirrors Android's NEGATIVE TEST 1 — decrypt() must reject malformed/
 *  garbage input with an exception rather than e.g. returning garbage text
 *  silently or crashing uncontrolled. */
private fun checkGarbageDecryptRejected(s: Strings): DiagResult {
    return try {
        CryptoManager.decrypt("AAAAAAAAAAAAAAAAAAAAAA==")
        DiagResult(DiagStatus.FAIL, s.diagGarbageAccepted)
    } catch (e: Exception) {
        DiagResult(DiagStatus.OK, s.diagGarbageRejected(e.javaClass.simpleName))
    }
}

/** Mirrors Android's NEGATIVE TEST 8 — a short and a long message shouldn't
 *  reveal their exact relative length through ciphertext size alone; the
 *  short one should come out padded well beyond its real length so a
 *  passive observer watching ciphertext sizes can't easily fingerprint
 *  message content by length. */
private fun checkPaddingObscuresLength(s: Strings): DiagResult {
    return try {
        val short = "Hi"
        val long = "A".repeat(1000)
        val pubKey = DesktopCryptoManager.getPublicKeyBase64()
        val pqPubKey = java.util.Base64.getDecoder().decode(SessionKeyManager.getLocalPrekeyBundle().pqKemPublicKey)
        val encShort = CryptoManager.encrypt(short, pubKey, pqPubKey)
        val encLong = CryptoManager.encrypt(long, pubKey, pqPubKey)
        val sizeShort = java.util.Base64.getDecoder().decode(encShort).size
        val sizeLong = java.util.Base64.getDecoder().decode(encLong).size
        if (sizeShort > short.length + 100)
            DiagResult(DiagStatus.OK, s.diagPaddingOk(sizeShort, short.length))
        else
            DiagResult(DiagStatus.WARN, s.diagPaddingWeak(sizeShort, short.length))
    } catch (e: Exception) {
        DiagResult(DiagStatus.WARN, s.diagPaddingError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 11 — group key generation (32-byte AES-256,
 *  actually random across two calls) plus per-member key distribution
 *  (encrypt the group key to a member's identity+PQ public key, decrypt it
 *  back, confirm round trip). Self-addressed, same pattern as the other
 *  self-tests above. */
private fun checkGroupKeyGenerationAndDistribution(s: Strings): DiagResult {
    return try {
        val groupKey = GroupManager.generateGroupKey()
        if (groupKey.size != 32) {
            return DiagResult(DiagStatus.FAIL, s.diagGroupKeyLength(groupKey.size))
        }
        val groupKey2 = GroupManager.generateGroupKey()
        if (groupKey.contentEquals(groupKey2)) {
            return DiagResult(DiagStatus.FAIL, s.diagGroupKeyNotRandom)
        }
        val myPubKey = DesktopCryptoManager.getPublicKeyBase64()
        val myPqPubKey = java.util.Base64.getDecoder().decode(SessionKeyManager.getLocalPrekeyBundle().pqKemPublicKey)
        val encryptedForMember = GroupManager.encryptGroupKeyForMember(groupKey, myPubKey, myPqPubKey)
        val decrypted = GroupManager.decryptGroupKey(encryptedForMember)
        if (groupKey.contentEquals(decrypted))
            DiagResult(DiagStatus.OK, s.diagGroupKeyOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagGroupKeyMemberMismatch)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagGroupKeyError(e.message.toString()))
    }
}

/** Mirrors Android's TEST 12 — group message encrypt/decrypt round trip
 *  (including emoji and a long message), IV randomness (two encryptions of
 *  the same plaintext under the same key must differ), GCM tamper
 *  detection on a group message, and wrong-group-key rejection. */
private fun checkGroupMessageEncryption(s: Strings): DiagResult {
    return try {
        val groupKey = GroupManager.generateGroupKey()
        val messages = listOf("Hello group! 👋", "Emoji test 🔐🛡️", "A".repeat(500))
        for (msg in messages) {
            val encrypted = GroupManager.encryptGroupMessage(msg, groupKey)
            val decrypted = GroupManager.decryptGroupMessage(encrypted, groupKey)
            if (decrypted != msg) {
                return DiagResult(DiagStatus.FAIL, s.diagGroupMsgRoundTrip)
            }
        }

        val enc1 = GroupManager.encryptGroupMessage("Same message", groupKey)
        val enc2 = GroupManager.encryptGroupMessage("Same message", groupKey)
        if (enc1 == enc2) {
            return DiagResult(DiagStatus.FAIL, s.diagGroupMsgIv)
        }

        val enc = GroupManager.encryptGroupMessage("Secret", groupKey)
        val decoded = java.util.Base64.getDecoder().decode(enc)
        decoded[decoded.size / 2] = (decoded[decoded.size / 2].toInt() xor 0xFF).toByte()
        val tampered = java.util.Base64.getEncoder().encodeToString(decoded)
        try {
            GroupManager.decryptGroupMessage(tampered, groupKey)
            return DiagResult(DiagStatus.FAIL, s.diagGroupMsgTamper)
        } catch (_: Exception) { /* expected */ }

        val wrongKey = GroupManager.generateGroupKey()
        val encMsg = GroupManager.encryptGroupMessage("Private", groupKey)
        try {
            GroupManager.decryptGroupMessage(encMsg, wrongKey)
            DiagResult(DiagStatus.FAIL, s.diagGroupMsgWrongKey)
        } catch (_: Exception) {
            DiagResult(DiagStatus.OK, s.diagGroupMsgOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagGroupMsgError(e.message.toString()))
    }
}

// ── Session tests helpers ───────────────────────────────────────────────────

private fun freshTestIdentity(): KeyPair {
    val kpg = KeyPairGenerator.getInstance("EC")
    kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
    return kpg.generateKeyPair()
}

private fun fingerprintOf(pub: java.security.PublicKey): String =
    MessageDigest.getInstance("SHA-256").digest(pub.encoded).take(8).joinToString("") { "%02X".format(it) }

private fun signWithTestIdentity(kp: KeyPair, message: String): String {
    val sig = Signature.getInstance("SHA256withECDSA")
    sig.initSign(kp.private)
    sig.update(message.toByteArray())
    return java.util.Base64.getEncoder().encodeToString(sig.sign())
}

/** Builds a validly self-signed PrekeyBundle for a throwaway identity,
 *  reusing this device's own real SPK/PQ prekeys (required — see the
 *  "X3DH-сессии" section comment in runSecurityDiagnostics() for why). */
private fun fakeBundleFor(fakeIdentity: KeyPair): SessionKeyManager.PrekeyBundle {
    val real = SessionKeyManager.getLocalPrekeyBundle()
    return SessionKeyManager.PrekeyBundle(
        identityKey = java.util.Base64.getEncoder().encodeToString(fakeIdentity.public.encoded),
        signedPrekey = real.signedPrekey,
        spkSignature = signWithTestIdentity(fakeIdentity, real.signedPrekey),
        spkId = real.spkId,
        oneTimePrekeys = emptyList(),
        pqKemPublicKey = real.pqKemPublicKey,
        pqKemSignature = signWithTestIdentity(fakeIdentity, real.pqKemPublicKey)
    )
}

private data class FakeSessionPair(val aliceId: String, val bobId: String)

/** Establishes one genuine two-party session between two throwaway
 *  identities via initiateSession()/receiveSession()'s identityOverride. */
private fun establishFakeSession(): FakeSessionPair {
    val fakeAlice = freshTestIdentity()
    val fakeBob = freshTestIdentity()
    val aliceId = fingerprintOf(fakeBob.public)
    val (_, x3dhHeader) = SessionKeyManager.initiateSession(aliceId, fakeBundleFor(fakeBob), identityOverride = fakeAlice)
    val bobId = fingerprintOf(fakeAlice.public)
    val fakeAliceB64 = java.util.Base64.getEncoder().encodeToString(fakeAlice.public.encoded)
    SessionKeyManager.receiveSession(bobId, fakeAliceB64, x3dhHeader, identityOverride = fakeBob)
    return FakeSessionPair(aliceId, bobId)
}

/** Mirrors Android's TESTS 13+14 — session initiation, round-trip
 *  encryption in both directions, and ratchet advancement (the same
 *  plaintext encrypted twice must produce different ciphertexts). */
private fun checkX3dhSessionRoundTrip(s: Strings): DiagResult {
    var aliceId = ""; var bobId = ""
    return try {
        val pair = establishFakeSession()
        aliceId = pair.aliceId; bobId = pair.bobId

        if (!SessionKeyManager.hasSession(aliceId) || !SessionKeyManager.hasSession(bobId)) {
            return DiagResult(DiagStatus.FAIL, s.diagX3dhNoSession)
        }

        val messages = listOf("Hello Bob 🔐", "Second message", "Third msg!")
        for (msg in messages) {
            val (ct, hdr) = SessionKeyManager.encryptWithSession(aliceId, msg)
            val dec = SessionKeyManager.decryptWithSession(bobId, ct, hdr)
            if (dec != msg) return DiagResult(DiagStatus.FAIL, s.diagX3dhRoundTrip)
        }

        val (ctB, hdrB) = SessionKeyManager.encryptWithSession(bobId, "Reply from Bob")
        val decB = SessionKeyManager.decryptWithSession(aliceId, ctB, hdrB)
        if (decB != "Reply from Bob") {
            return DiagResult(DiagStatus.FAIL, s.diagX3dhReverse)
        }

        val (ct1, hdr1) = SessionKeyManager.encryptWithSession(aliceId, "Same")
        val (ct2, hdr2) = SessionKeyManager.encryptWithSession(aliceId, "Same")
        if (ct1 == ct2) {
            return DiagResult(DiagStatus.FAIL, s.diagX3dhRatchet)
        }
        SessionKeyManager.decryptWithSession(bobId, ct1, hdr1)
        SessionKeyManager.decryptWithSession(bobId, ct2, hdr2)

        DiagResult(DiagStatus.OK, s.diagX3dhOk)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagX3dhError(e.message.toString()))
    } finally {
        if (aliceId.isNotEmpty()) SessionKeyManager.deleteSession(aliceId)
        if (bobId.isNotEmpty()) SessionKeyManager.deleteSession(bobId)
    }
}

/** Mirrors Android's TEST 15 — three messages encrypted in order, then
 *  decrypted out of order (0, 2, 1); the ratchet's skipped-key handling
 *  must still recover all three. */
private fun checkOutOfOrderDelivery(s: Strings): DiagResult {
    var aliceId = ""; var bobId = ""
    return try {
        val pair = establishFakeSession()
        aliceId = pair.aliceId; bobId = pair.bobId

        val msgs = listOf("Out0", "Out1", "Out2")
        val encrypted = msgs.map { SessionKeyManager.encryptWithSession(aliceId, it) }

        val dec0 = SessionKeyManager.decryptWithSession(bobId, encrypted[0].first, encrypted[0].second)
        val dec2 = SessionKeyManager.decryptWithSession(bobId, encrypted[2].first, encrypted[2].second)
        val dec1 = SessionKeyManager.decryptWithSession(bobId, encrypted[1].first, encrypted[1].second)

        if (dec0 == "Out0" && dec1 == "Out1" && dec2 == "Out2")
            DiagResult(DiagStatus.OK, s.diagOutOfOrderOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagOutOfOrderFail(dec0, dec1, dec2))
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagOutOfOrderError(e.message.toString()))
    } finally {
        if (aliceId.isNotEmpty()) SessionKeyManager.deleteSession(aliceId)
        if (bobId.isNotEmpty()) SessionKeyManager.deleteSession(bobId)
    }
}

/** Mirrors Android's TEST 16 — a ciphertext from one session pair must
 *  not decrypt under a completely unrelated second session pair's keys. */
private fun checkSessionIsolation(s: Strings): DiagResult {
    var aliceId = ""; var bobId = ""
    var malloryId = ""; var eveId = ""
    return try {
        val pair = establishFakeSession()
        aliceId = pair.aliceId; bobId = pair.bobId
        val (ctIso, hdrIso) = SessionKeyManager.encryptWithSession(aliceId, "Secret")

        val other = establishFakeSession()
        malloryId = other.aliceId; eveId = other.bobId

        try {
            val fakeDecrypt = SessionKeyManager.decryptWithSession(malloryId, ctIso, hdrIso)
            DiagResult(DiagStatus.FAIL, s.diagIsolationBroken(fakeDecrypt))
        } catch (_: Exception) {
            DiagResult(DiagStatus.OK, s.diagIsolationOk)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagIsolationError(e.message.toString()))
    } finally {
        listOf(aliceId, bobId, malloryId, eveId).filter { it.isNotEmpty() }.forEach { SessionKeyManager.deleteSession(it) }
    }
}

/** Mirrors Android's NEGATIVE TEST 6 — a message key is single-use; the
 *  same (ciphertext, header) pair must decrypt successfully once and be
 *  rejected on a second attempt (the key was already discarded). */
private fun checkReplayAttackRejected(s: Strings): DiagResult {
    var aliceId = ""; var bobId = ""
    return try {
        val pair = establishFakeSession()
        aliceId = pair.aliceId; bobId = pair.bobId

        val (ct, hdr) = SessionKeyManager.encryptWithSession(aliceId, "Replay me")
        val first = SessionKeyManager.decryptWithSession(bobId, ct, hdr)
        if (first != "Replay me") {
            return DiagResult(DiagStatus.WARN, s.diagReplayUnexpected)
        }
        try {
            SessionKeyManager.decryptWithSession(bobId, ct, hdr)
            DiagResult(DiagStatus.FAIL, s.diagReplayAccepted)
        } catch (_: Exception) {
            DiagResult(DiagStatus.OK, s.diagReplayRejected)
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagReplayError(e.message.toString()))
    } finally {
        if (aliceId.isNotEmpty()) SessionKeyManager.deleteSession(aliceId)
        if (bobId.isNotEmpty()) SessionKeyManager.deleteSession(bobId)
    }
}

/** Mirrors Android's TEST 7 — flips a byte of a valid encoded public key so
 *  it (very likely) no longer decodes to a point actually on the curve,
 *  then confirms CryptoManager.loadPublicKey() rejects it rather than
 *  silently accepting an off-curve point (which could otherwise leak
 *  private-key bits via an invalid-curve ECDH attack). Desktop's
 *  loadPublicKey() already calls validateECPoint() internally — this test
 *  just confirms that guard actually fires. */
private fun checkInvalidCurveAttackProtection(s: Strings): DiagResult {
    return try {
        val validKey = DesktopCryptoManager.getPublicKeyBase64()
        val keyBytes = java.util.Base64.getDecoder().decode(validKey)
        val offCurve = keyBytes.copyOf()
        offCurve[offCurve.size - 1] = (offCurve[offCurve.size - 1].toInt() xor 0xFF).toByte()
        val offCurveB64 = java.util.Base64.getEncoder().encodeToString(offCurve)
        try {
            CryptoManager.loadPublicKey(offCurveB64)
            DiagResult(DiagStatus.FAIL, s.diagInvalidCurveAccepted)
        } catch (e: Exception) {
            DiagResult(DiagStatus.OK, s.diagInvalidCurveRejected(e.javaClass.simpleName))
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagInvalidCurveError(e.message.toString()))
    }
}

private fun checkEcdhPublicKeyFormat(s: Strings): DiagResult {
    return try {
        val pub64 = DesktopCryptoManager.getPublicKeyBase64()
        val bytes = java.util.Base64.getDecoder().decode(pub64)
        val ok = bytes.isNotEmpty() && bytes[0] == 0x30.toByte() && bytes.size in 88..96
        if (ok)
            DiagResult(DiagStatus.OK,   s.diagPubKeyOk(bytes.size))
        else
            DiagResult(DiagStatus.WARN, s.diagPubKeyBadFormat(bytes.size))
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagPubKeyError(e.message.toString()))
    }
}

// ─── Storage checks ───────────────────────────────────────────────────────────

private fun checkSmkStatus(s: Strings): DiagResult =
    if (StorageKeyManager.isUnlocked)
        DiagResult(DiagStatus.OK,   s.diagSmkUnlocked)
    else
        DiagResult(DiagStatus.WARN, s.diagSmkLocked)

private fun checkBinaryIntegrity(s: Strings): DiagResult {
    return try {
        val loc = object {}.javaClass.protectionDomain?.codeSource?.location
            ?: return DiagResult(DiagStatus.WARN, s.diagIntegrityNoDomain)
        val codeFile = File(loc.toURI())

        if (!codeFile.exists() || codeFile.isDirectory) {
            // Dev mode — classes dir, не JAR
            return DiagResult(DiagStatus.INFO, s.diagIntegrityDev)
        }

        val md = MessageDigest.getInstance("SHA-256")
        codeFile.inputStream().use { ins ->
            val buf = ByteArray(65536)
            var n: Int
            while (ins.read(buf).also { n = it } >= 0) md.update(buf, 0, n)
        }
        val currentHash = md.digest().take(8).joinToString("") { "%02x".format(it) }
        val stored = DesktopStorage.get("binary_hash_v1")

        when {
            stored == null -> {
                DesktopStorage.put("binary_hash_v1", currentHash)
                DiagResult(DiagStatus.OK, s.diagIntegrityRegistered(currentHash))
            }
            stored == currentHash ->
                DiagResult(DiagStatus.OK,   s.diagIntegrityUnchanged(currentHash))
            else ->
                DiagResult(DiagStatus.FAIL, s.diagIntegrityChanged(stored, currentHash))
        }
    } catch (e: Exception) {
        DiagResult(DiagStatus.WARN, s.diagIntegrityError(e.message.toString()))
    }
}

private fun checkSecureDeletion(s: Strings): DiagResult {
    return try {
        val tmp = File.createTempFile("Subrosa-sec-", ".tmp")
        tmp.writeBytes(ByteArray(4096) { 0xFF.toByte() })
        DesktopStorage.secureDelete(tmp)
        if (!tmp.exists())
            DiagResult(DiagStatus.OK,   s.diagSecureDeleteOk)
        else
            DiagResult(DiagStatus.FAIL, s.diagSecureDeleteFail)
    } catch (e: Exception) {
        DiagResult(DiagStatus.FAIL, s.diagSecureDeleteError(e.message.toString()))
    }
}

// ─── Runtime environment checks ───────────────────────────────────────────────

private fun checkSwapProtection(s: Strings): DiagResult {
    if (NativeProtection.memoryLockSupported)
        return DiagResult(DiagStatus.OK, s.diagMlockActive)
    // Probe: try to allocate a small locked buffer to update the flag
    val buf = NativeProtection.allocateLockedBuffer(32)
    buf?.free()
    return if (NativeProtection.memoryLockSupported)
        DiagResult(DiagStatus.OK, s.diagMlockActive)
    else
        DiagResult(DiagStatus.WARN,
            s.diagMlockUnavailable)
}

private fun checkScreenCapture(s: Strings): DiagResult {
    if (NativeProtection.screenCaptureProtected)
        return DiagResult(DiagStatus.OK, s.diagScreenCaptureExcluded)
    val os = System.getProperty("os.name", "").lowercase()
    val api = when {
        os.contains("win") -> "User32.SetWindowDisplayAffinity"
        os.contains("mac") -> "NSWindowSharingNone (AppKit)"
        else               -> "X11/Wayland compositor API"
    }
    return DiagResult(DiagStatus.WARN, s.diagScreenCaptureUnprotected(api))
}

private fun checkKeyloggerProtection(s: Strings): DiagResult =
    DiagResult(DiagStatus.INFO,
        s.diagKeyloggers)

private fun checkSandboxing(s: Strings): DiagResult {
    val sm = System.getSecurityManager()
    return if (sm != null)
        DiagResult(DiagStatus.OK,   s.diagSandboxActive(sm.javaClass.simpleName))
    else
        DiagResult(DiagStatus.WARN,
            s.diagSandboxNone)
}
