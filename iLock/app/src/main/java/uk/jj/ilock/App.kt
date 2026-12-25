// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock

import android.app.Application
import uk.jj.ilock.data.EventLog
import uk.jj.ilock.data.NotifLog
import uk.jj.ilock.data.Store
import uk.jj.ilock.service.Guard

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Str.init(this)
        Store.init(this)
        EventLog.init(this)
        NotifLog.init(this)
        Guard.init(this)
        Guard.ensureRunningSoon()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        Guard.languageChanged()
    }
}
