package io.github.outlinesplitter

import android.content.Context

/**
 * Übersetzte Texte für Code außerhalb von Compose (Ablauf, Aufteil-Logik, Speicher, Dienst).
 * [AppLanguage.install] hinterlegt einen Kontext in der gewählten Sprache.
 */
object Txt {
    @Volatile private var ctx: Context? = null

    fun install(localized: Context) { ctx = localized }

    fun get(id: Int, vararg args: Any?): String {
        val c = ctx ?: return "#$id"
        return if (args.isEmpty()) c.getString(id) else c.getString(id, *args)
    }

    /** Nutzerinhalt in Anzeige-Texten als eigene Leserichtung einbetten (Arabisch/Urdu); nie für Dateinamen. */
    fun iso(s: String) = "\u2068$s\u2069"

    fun plural(id: Int, count: Int, vararg args: Any?): String {
        val c = ctx ?: return "#$id:$count"
        val a: Array<out Any?> = if (args.isEmpty()) arrayOf(count) else args
        return c.resources.getQuantityString(id, count, *a)
    }
}
