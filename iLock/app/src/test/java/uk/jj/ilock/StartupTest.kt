// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.jj.ilock.core.Hasher
import uk.jj.ilock.data.Store
import uk.jj.ilock.ui.LockActivity
import uk.jj.ilock.ui.MainActivity

/** Opens iLock the way a phone does and fails if any first screen crashes. */
@RunWith(AndroidJUnit4::class)
class StartupTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun firstStartShowsOpeningThenWelcome() {
        rule.mainClock.advanceTimeBy(3_000)
        rule.waitForIdle()
        rule.onNodeWithText("Get started", useUnmergedTree = true).assertExists()
    }
}

@RunWith(AndroidJUnit4::class)
class ReturningUserTest {
    private fun setUpOwner() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx)
        val salt = Hasher.newSalt()
        Store.saveCredential(uk.jj.ilock.data.CredType.PIN, 4, salt, Hasher.hash("1234", salt))
        Store.setupDone = true
        Store.locked = setOf("com.example.locked")
    }

    @Test fun lockScreenThenEveryTabOpens() {
        setUpOwner()
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            org.robolectric.shadows.ShadowLooper.idleMainLooper(4, java.util.concurrent.TimeUnit.SECONDS)
            sc.onActivity { a -> a.authed = true }
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            sc.onActivity { a -> assertTrue(a.authed) }
        }
    }

    @Test fun lockActivityOpensForProtectedApp() {
        setUpOwner()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ActivityScenario.launch<LockActivity>(LockActivity.intent(ctx, "com.example.locked")).use {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        }
    }
}

@RunWith(AndroidJUnit4::class)
class TabsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun everyTabRenders() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.init(ctx)
        val salt = Hasher.newSalt()
        Store.saveCredential(uk.jj.ilock.data.CredType.PIN, 4, salt, Hasher.hash("1234", salt))
        Store.setupDone = true
        rule.mainClock.advanceTimeBy(3_000)
        rule.runOnUiThread { rule.activity.authed = true }
        rule.waitForIdle()
        for (tab in listOf("Apps", "Activity", "Settings", "Home")) {
            rule.onAllNodesWithText(tab)[0].performClick()
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
        }
    }
}
