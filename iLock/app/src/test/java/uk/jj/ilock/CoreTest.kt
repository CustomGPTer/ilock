// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.jj.ilock.core.EngineConfig
import uk.jj.ilock.core.Hasher
import uk.jj.ilock.core.BackupCrypto
import uk.jj.ilock.core.LockEngine
import uk.jj.ilock.core.Lockout
import uk.jj.ilock.core.Relock
import uk.jj.ilock.core.RelockRule
import uk.jj.ilock.core.inWindow

class CoreTest {

    private class Cfg : EngineConfig {
        override var masterOn = true
        val locked = mutableSetOf("bank", "chat")
        var mode = Relock.IMMEDIATE
        var delay = 60_000L
        var paused = false
        override fun isProtected(pkg: String) = pkg in locked
        override fun ruleFor(pkg: String) = RelockRule(mode, delay)
        override fun standDown(pkg: String) = paused
    }

    private var now = 0L
    private val cfg = Cfg()
    private val engine = LockEngine(cfg) { now }

    @Test fun unprotectedAppNeverLocks() {
        assertFalse(engine.onForeground("launcher"))
        assertFalse(engine.onForeground("maps"))
    }

    @Test fun protectedAppLocksUntilUnlocked() {
        assertTrue(engine.onForeground("bank"))
        engine.onUnlocked("bank")
        assertFalse(engine.onForeground("bank"))
        assertFalse(engine.needsLock("bank"))
    }

    @Test fun immediateRelocksOnLeaving() {
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onForeground("launcher")
        assertTrue(engine.onForeground("bank"))
    }

    @Test fun delayKeepsAppOpenUntilTimePasses() {
        cfg.mode = Relock.DELAY
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onForeground("launcher")
        now += 30_000
        assertFalse(engine.onForeground("bank"))
        engine.onForeground("launcher")
        now += 61_000
        assertTrue(engine.onForeground("bank"))
    }

    @Test fun delayRestartsEachTimeYouLeave() {
        cfg.mode = Relock.DELAY
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onForeground("launcher"); now += 50_000
        assertFalse(engine.onForeground("bank"))
        now += 50_000
        engine.onForeground("launcher"); now += 50_000
        assertFalse(engine.onForeground("bank"))
    }

    @Test fun screenOffModeSurvivesLeavingButNotScreenOff() {
        cfg.mode = Relock.SCREEN_OFF
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onForeground("launcher"); now += 3_600_000
        assertFalse(engine.onForeground("bank"))
        engine.onScreenOff()
        assertTrue(engine.needsLock("bank"))
    }

    @Test fun screenOffStartsTheDelayClock() {
        cfg.mode = Relock.DELAY
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onScreenOff()
        now += 10_000
        assertFalse(engine.needsLock("bank"))
        engine.onScreenOff()
        now += 61_000
        assertTrue(engine.needsLock("bank"))
    }

    @Test fun lockAllNowForgetsEveryUnlock() {
        cfg.mode = Relock.SCREEN_OFF
        engine.onForeground("bank"); engine.onUnlocked("bank")
        engine.onForeground("chat"); engine.onUnlocked("chat")
        engine.lockAllNow()
        assertTrue(engine.needsLock("bank"))
        assertTrue(engine.needsLock("chat"))
    }

    @Test fun masterSwitchAndPauseStandDown() {
        cfg.masterOn = false
        assertFalse(engine.onForeground("bank"))
        cfg.masterOn = true; cfg.paused = true
        assertFalse(engine.onForeground("bank"))
        cfg.paused = false
        assertTrue(engine.needsLock("bank"))
    }

    @Test fun unlockingOneAppDoesNotUnlockAnother() {
        engine.onForeground("bank"); engine.onUnlocked("bank")
        assertTrue(engine.onForeground("chat"))
    }

    @Test fun hashingIsSaltedAndVerifies() {
        val s1 = Hasher.newSalt(); val s2 = Hasher.newSalt()
        val h1 = Hasher.hash("1234", s1)
        assertNotEquals(h1, Hasher.hash("1234", s2))
        assertTrue(Hasher.matches("1234", s1, h1))
        assertFalse(Hasher.matches("1235", s1, h1))
        assertFalse(Hasher.matches("1234", "", ""))
    }

    @Test fun legacyCredentialRemainsVerifiable() {
        val bytes = ByteArray(16) { it.toByte() }
        val salt = bytes.joinToString("") { "%02x".format(it) }
        val spec = javax.crypto.spec.PBEKeySpec("test-password".toCharArray(), bytes, 30_000, 256)
        val old = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
        assertTrue(Hasher.needsUpgrade(old))
        assertTrue(Hasher.matches("test-password", salt, old))
        assertFalse(Hasher.needsUpgrade(Hasher.hash("test-password", salt)))
    }

    @Test fun malformedCredentialIsRejected() {
        assertFalse(Hasher.matches("test", "zz", "v2:invalid"))
        assertFalse(Hasher.matches("test", "", "v2:invalid"))
    }

    @Test fun encryptedBackupRoundTrips() {
        val data = "{\"version\":1}".toByteArray()
        val phrase = "test passphrase 123"
        val encrypted = BackupCrypto.encrypt(data, phrase)
        assertTrue(data.contentEquals(BackupCrypto.decrypt(encrypted, phrase)))
        assertFalse(encrypted.contentEquals(BackupCrypto.encrypt(data, phrase)))
    }

    @Test fun encryptedBackupRejectsWrongPasswordAndChanges() {
        val encrypted = BackupCrypto.encrypt("test".toByteArray(), "test passphrase 123")
        assertTrue(runCatching { BackupCrypto.decrypt(encrypted, "another passphrase") }.isFailure)
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        assertTrue(runCatching { BackupCrypto.decrypt(encrypted, "test passphrase 123") }.isFailure)
    }

    @Test fun recoveryCodeShapeAndNormalising() {
        val code = Hasher.newRecoveryCode()
        assertTrue(Regex("[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}").matches(code))
        assertEquals(code.replace("-", ""), Hasher.normaliseRecovery(code.lowercase().replace("-", " ")))
        assertEquals("mrs smith", Hasher.normaliseAnswer("  Mrs   SMITH "))
    }

    @Test fun lockoutGrowsThenCaps() {
        assertEquals(30_000L, Lockout.delayMs(0))
        assertEquals(60_000L, Lockout.delayMs(1))
        assertEquals(300_000L, Lockout.delayMs(2))
        assertEquals(300_000L, Lockout.delayMs(9))
    }

    @Test fun timeWindowHandlesMidnight() {
        assertTrue(inWindow(600, 540, 1020))
        assertFalse(inWindow(1020, 540, 1020))
        assertTrue(inWindow(30, 1320, 420))
        assertTrue(inWindow(1400, 1320, 420))
        assertFalse(inWindow(600, 1320, 420))
        assertFalse(inWindow(600, 600, 600))
    }
}
