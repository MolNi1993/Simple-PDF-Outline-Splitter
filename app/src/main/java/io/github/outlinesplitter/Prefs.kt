package io.github.outlinesplitter

import android.content.Context
import android.net.Uri

/** Dauerhafte Einstellungen (überleben Neustart und Zurücksetzen). */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var defaultOutputTree: Uri?
        get() = sp.getString(KEY_OUT, null)?.let(Uri::parse)
        set(v) { sp.edit().putString(KEY_OUT, v?.toString()).apply() }

    /** Für jede Eingabedatei einen eigenen Unterordner anlegen (verhindert Namenskollisionen). */
    var subfolderPerInput: Boolean
        get() = sp.getBoolean(KEY_SUB, true)
        set(v) { sp.edit().putBoolean(KEY_SUB, v).apply() }

    var mode: SplitMode
        get() = runCatching { SplitMode.valueOf(sp.getString("mode", null) ?: "WHOLE") }.getOrDefault(SplitMode.WHOLE)
        set(v) { sp.edit().putString("mode", v.name).apply() }

    /** Ganzes PDF: aufteilen bis zu dieser Gliederungsebene (1 = oberste). */
    var level: Int
        get() = sp.getInt("level", 1).coerceIn(1, 9)
        set(v) { sp.edit().putInt("level", v).apply() }

    var mergeSelection: Boolean
        get() = sp.getBoolean("merge", false)
        set(v) { sp.edit().putBoolean("merge", v).apply() }

    var sharePages: Boolean
        get() = sp.getBoolean("share_pages", true)
        set(v) { sp.edit().putBoolean("share_pages", v).apply() }

    var keepPageNumbers: Boolean
        get() = sp.getBoolean("keep_page_numbers", true)
        set(v) { sp.edit().putBoolean("keep_page_numbers", v).apply() }

    var attachmentsInEveryPart: Boolean
        get() = sp.getBoolean("attachments_every_part", true)
        set(v) { sp.edit().putBoolean("attachments_every_part", v).apply() }

    /** Verlustfrei verkleinern (Text-Kodierung von Bildern/Inhalten entfernen). */
    var shrinkLossless: Boolean
        get() = sp.getBoolean("shrink_lossless", true)
        set(v) { sp.edit().putBoolean("shrink_lossless", v).apply() }

    companion object {
        private const val KEY_OUT = "default_output_tree"
        private const val KEY_SUB = "subfolder_per_input"
    }
}
