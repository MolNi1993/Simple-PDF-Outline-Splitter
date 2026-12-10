package io.github.outlinesplitter

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Sprache der Oberfläche (11 Sprachen). Gespeichert in den App-Einstellungen; Standard laut Ausführung
 * ([BuildConfig.DEFAULT_LANGUAGE]). Die Activity bekommt einen Kontext in dieser Sprache (attachBaseContext),
 * Dienst und Ablauf holen ihre Texte über [Txt].
 */
object AppLanguage {
    /** Reihenfolge der Auswahlliste. */
    val codes = listOf("de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur")

    /** Name jeder Sprache in ihr selbst (bleibt in jeder Oberflächensprache gleich). */
    val nativeNames = mapOf(
        "de" to "Deutsch",
        "en" to "English",
        "zh" to "中文（普通话）",
        "hi" to "हिन्दी",
        "es" to "Español",
        "fr" to "Français",
        "ar" to "العربية",
        "bn" to "বাংলা",
        "pt" to "Português",
        "ru" to "Русский",
        "ur" to "اردو"
    )

    private const val PREFS = "settings"
    private const val KEY_LANG = "ui_language"
    private const val KEY_CHOSEN = "ui_language_chosen"

    /** Gebietsschema der aktuellen Oberflächensprache (für Zahlen und Datumsangaben). */
    @Volatile var locale: Locale = localeOf(BuildConfig.DEFAULT_LANGUAGE)
        private set

    fun localeOf(code: String): Locale = when (code) {
        "zh" -> Locale.SIMPLIFIED_CHINESE
        else -> Locale.forLanguageTag(code)
    }

    private fun sp(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): String =
        sp(context).getString(KEY_LANG, null)?.takeIf { it in codes } ?: BuildConfig.DEFAULT_LANGUAGE

    /** Name der Sprache [code] in der Sprache [inLocale] (z. B. „Französisch“), sofern das System ihn kennt. */
    fun displayName(code: String, inLocale: Locale): String =
        localeOf(code).getDisplayLanguage(inLocale).replaceFirstChar { it.titlecase(inLocale) }

    /** Kontext mit der gewählten (oder angegebenen) Sprache und passender Leserichtung. */
    fun wrap(base: Context, code: String = current(base)): Context {
        val loc = localeOf(code)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return base.createConfigurationContext(cfg)
    }

    /** Texte für Dienst, Benachrichtigungen und Ablauf auf die gewählte Sprache einstellen. */
    fun install(context: Context) {
        val app = context.applicationContext ?: context
        val code = current(app)
        locale = localeOf(code)
        Txt.install(wrap(app, code))
    }

    fun set(context: Context, code: String) {
        if (code !in codes) return
        sp(context).edit().putString(KEY_LANG, code).apply()
        install(context)
        SplitService.createChannels(context.applicationContext ?: context)
        DebugLog.i("UI language set to: $code")
    }

    /** GitHub-Ausführung: Sprachwahl-Bildschirm beim ersten Start, bis eine Sprache bestätigt wurde. */
    fun needsFirstStartChoice(context: Context): Boolean =
        BuildConfig.LANGUAGE_PICKER_ON_FIRST_START && !sp(context).getBoolean(KEY_CHOSEN, false)

    fun confirmChoice(context: Context) {
        sp(context).edit().putBoolean(KEY_CHOSEN, true).apply()
        DebugLog.i("First-start language confirmed: ${current(context)}")
    }
}
