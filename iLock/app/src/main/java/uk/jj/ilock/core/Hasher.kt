// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Salted, slow hashing for the unlock code, recovery code and security answer. Nothing is stored in clear. */
object Hasher {
    private const val LEGACY_ITERATIONS = 30_000
    private const val ITERATIONS = 210_000
    private const val PREFIX = "v2:"
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val rng = SecureRandom()

    fun newSalt(): String = ByteArray(16).also { rng.nextBytes(it) }.toHex()

    fun hash(secret: String, salt: String): String = PREFIX + derive(secret, salt, ITERATIONS)

    private fun derive(secret: String, salt: String, iterations: Int): String {
        val spec = PBEKeySpec(secret.toCharArray(), salt.hexToBytes(), iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toHex()
        } finally {
            spec.clearPassword()
        }
    }

    fun matches(secret: String, salt: String, expected: String): Boolean {
        if (salt.isEmpty() || expected.isEmpty()) return false
        return try {
            val actual = if (expected.startsWith(PREFIX)) hash(secret, salt) else derive(secret, salt, LEGACY_ITERATIONS)
            MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
        } catch (_: IllegalArgumentException) { false }
    }

    fun needsUpgrade(expected: String) = expected.isNotEmpty() && !expected.startsWith(PREFIX)

    /** A 12-character recovery code shown once at setup, e.g. K7QM-2XHP-9TDV. */
    fun newRecoveryCode(): String {
        val raw = (1..12).map { RECOVERY_ALPHABET[rng.nextInt(RECOVERY_ALPHABET.length)] }.joinToString("")
        return raw.chunked(4).joinToString("-")
    }

    fun normaliseRecovery(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }

    fun normaliseAnswer(input: String): String =
        input.trim().lowercase().split(Regex("\\s+")).joinToString(" ")

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray =
        ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
