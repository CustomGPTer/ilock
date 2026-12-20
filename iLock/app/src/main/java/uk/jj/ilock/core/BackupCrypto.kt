// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock.core

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Versioned encrypted settings file; the header is authenticated as associated data. */
object BackupCrypto {
    private val magic = byteArrayOf(73, 76, 79, 67, 75, 1)
    const val MAX_BYTES = 2 * 1024 * 1024
    private fun key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 210_000, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword() }
    }
    private fun crypt(mode: Int, key: SecretKeySpec, nonce: ByteArray, data: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, key, GCMParameterSpec(128, nonce)); updateAAD(magic); doFinal(data)
    }
    fun encrypt(clear: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 12 && clear.size <= MAX_BYTES - 50)
        val random = SecureRandom(); val salt = ByteArray(16).also(random::nextBytes); val nonce = ByteArray(12).also(random::nextBytes)
        return magic + salt + nonce + crypt(Cipher.ENCRYPT_MODE, key(passphrase, salt), nonce, clear)
    }
    fun decrypt(bytes: ByteArray, passphrase: String): ByteArray {
        require(bytes.size in 50..MAX_BYTES && bytes.copyOfRange(0, 6).contentEquals(magic))
        return crypt(Cipher.DECRYPT_MODE, key(passphrase, bytes.copyOfRange(6, 22)), bytes.copyOfRange(22, 34), bytes.copyOfRange(34, bytes.size))
    }
}
