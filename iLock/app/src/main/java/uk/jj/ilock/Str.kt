// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/** On-screen text, read from res/values/strings.xml in the phone's language or the one chosen in Settings. */
object Str {
    private const val PREFS = "language"
    private const val KEY = "app_language"
    @Volatile private var app: Context? = null
    @Volatile private var fixed: Context? = null
    @Volatile private var fixedTag = ""

    /** Languages the app has text for, in the order shown. Keep res/xml/locales_config.xml in step. */
    val LANGUAGES = listOf("en", "zh-CN", "de", "es", "fr", "pt-BR", "ru", "hi")
    /** Each language's name written in that language, matching [LANGUAGES]. */
    private val NAMES = listOf("English", "简体中文", "Deutsch", "Español", "Français", "Português (Brasil)", "Русский", "हिन्दी")

    fun init(context: Context) { app = context }

    fun t(id: Int): String = context().getString(id)
    fun f(id: Int, vararg args: Any?): String = context().getString(id, *args)
    /** Counted text, with the right plural form for the language. */
    fun q(id: Int, n: Int, vararg args: Any?): String = context().resources.getQuantityString(id, n, *args)

    /** How dates and numbers are written: the phone's way, or that of the language picked here. */
    fun locale(): Locale = language().let { if (it.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(it) }

    /** The language the words are shown in, for dates beside them. */
    fun words(): Locale = t(R.string.language_code).let { if (it == "en") Locale.UK else Locale.forLanguageTag(it) }

    private fun prefs() = app!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The in-app choice: "" follows the phone (and Android's App languages); a tag from [LANGUAGES] fixes the language. */
    fun language(): String = prefs().getString(KEY, "").orEmpty().let { if (it in LANGUAGES) it else "" }
    fun choose(tag: String) { prefs().edit().putString(KEY, tag).commit() }
    /** The name shown in Settings, written in its own language. */
    fun name(tag: String): String = LANGUAGES.indexOf(tag).let { if (it < 0) t(R.string.language_automatic) else NAMES[it] }

    /** Call from attachBaseContext so a screen, its dialogs and its layouts all use the chosen language. */
    fun apply(activity: Activity) {
        if (app == null) app = activity.baseContext.applicationContext ?: return
        val tag = language()
        if (tag.isNotEmpty()) activity.applyOverrideConfiguration(only(tag))
    }

    private fun only(tag: String) = Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) }

    /** The app's context in the language being shown. */
    private fun context(): Context {
        val base = app!!
        val tag = language()
        if (tag.isEmpty()) return base
        fixed?.let { if (tag == fixedTag) return it }
        return base.createConfigurationContext(only(tag)).also { fixed = it; fixedTag = tag }
    }
}
