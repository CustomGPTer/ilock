// SPDX-License-Identifier: GPL-3.0-only
// iLock – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.ilock

/** Words iLock saves or compares in English, put into the chosen language only when they are shown. */
object Words {
    private val questions = mapOf(
        "What was the name of your primary school teacher?" to R.string.question_teacher,
        "What was the first film you saw at the cinema?" to R.string.question_film,
        "What was the name of your first pet?" to R.string.question_pet,
        "What is your magic keyword?" to R.string.question_keyword
    )
    private val categories = mapOf(
        "All categories" to R.string.category_all,
        "Banking" to R.string.category_banking,
        "Messaging" to R.string.category_messaging,
        "Social" to R.string.category_social,
        "Productivity" to R.string.category_productivity,
        "Other" to R.string.category_other
    )
    private val sections = mapOf(
        "All" to R.string.section_all,
        "Protection" to R.string.section_protection,
        "Appearance" to R.string.section_appearance,
        "Privacy" to R.string.section_privacy,
        "Help" to R.string.section_help
    )

    /** The security question is stored in English, so a question set in one language can be answered in another. */
    fun question(saved: String): String = show(questions, saved)
    fun category(name: String): String = show(categories, name)
    fun section(name: String): String = show(sections, name)

    private fun show(names: Map<String, Int>, name: String): String = names[name]?.let { Str.t(it) } ?: name
}
