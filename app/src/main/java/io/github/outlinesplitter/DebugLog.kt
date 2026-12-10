package io.github.outlinesplitter

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Ausführliches Debug-Protokoll als .txt-Datei (eine Datei je Nutzung, d. h. je App-Start; die letzten 30 bleiben).
 * Die Einträge sind auf Englisch, damit Protokolle aus allen Oberflächensprachen vergleichbar bleiben.
 *
 * Wann protokolliert wird:
 *  - automatisch in den ersten 24 Stunden nach der Erstinstallation (Updates zählen nicht als Neuinstallation),
 *  - danach nur in den ersten [minutesAfterStart] Minuten nach jedem Start der App (Standard 1 Minute;
 *    einstellbar bis „dauerhaft“),
 *  - jederzeit manuell „Jetzt aktivieren“ (gilt bis zum Beenden der App),
 *  - ein Aufteil-Lauf, der während aktiver Protokollierung beginnt, wird bis zu seinem Ende protokolliert.
 * Absturzberichte werden immer geschrieben, auch wenn die Protokollierung gerade ruht.
 * Inhalt: Dateinamen, Schritte, Zeiten, Gerätemodell, Fehler – keine PDF-Inhalte; kein Upload.
 */
object DebugLog {
    private const val MAX_FILES = 30
    const val INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
    const val FOREVER = -1
    private const val PREFS = "debuglog"
    private const val KEY_MINUTES = "minutes_after_start"

    private val tsFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)
    private val fileFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    private var appContext: Context? = null
    @Volatile private var startedAt = 0L
    @Volatile private var installedAt = 0L
    @Volatile var minutesAfterStart = 1
        private set
    @Volatile var manual = false
        private set
    private val holds = AtomicInteger(0)
    @Volatile private var wasActive = false

    @Volatile var currentFile: File? = null
        private set

    fun logDir(context: Context): File = File(context.filesDir, "logs").apply { mkdirs() }

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        startedAt = System.currentTimeMillis()
        installedAt = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(0L)
        minutesAfterStart = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_MINUTES, 1)
    }

    // ------------------------------------------------------------------ Zustand

    fun inInstallWindow(now: Long = System.currentTimeMillis()) = installedAt > 0 && now < installedAt + INSTALL_WINDOW_MS

    fun isActive(now: Long = System.currentTimeMillis()): Boolean =
        manual || holds.get() > 0 || minutesAfterStart == FOREVER || inInstallWindow(now) ||
            now < startedAt + minutesAfterStart * 60_000L

    private fun shortDateTime(t: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, AppLanguage.locale).format(Date(t))

    private fun shortTime(t: Long): String =
        DateFormat.getTimeInstance(DateFormat.MEDIUM, AppLanguage.locale).format(Date(t))

    /** Erklärung für Einstellungen und „Über die App“ (in der Oberflächensprache). */
    fun statusText(now: Long = System.currentTimeMillis()): String = when {
        manual -> Txt.get(R.string.log_status_manual)
        minutesAfterStart == FOREVER -> Txt.get(R.string.log_status_forever)
        inInstallWindow(now) -> Txt.get(R.string.log_status_install, shortDateTime(installedAt + INSTALL_WINDOW_MS))
        now < startedAt + minutesAfterStart * 60_000L ->
            Txt.get(R.string.log_status_until, shortTime(startedAt + minutesAfterStart * 60_000L), minutesLabel(minutesAfterStart))
        holds.get() > 0 -> Txt.get(R.string.log_status_run)
        else -> Txt.get(R.string.log_status_idle, minutesLabel(minutesAfterStart))
    }

    /** „5 Minuten“ bzw. „dauerhaft“ in der Oberflächensprache. */
    fun minutesLabel(m: Int): String =
        if (m == FOREVER) Txt.get(R.string.log_forever_lower) else Txt.plural(R.plurals.minutes_n, m, m)

    /** Grund der Protokollierung (für die Protokolldatei, Englisch). */
    fun reasonText(now: Long = System.currentTimeMillis()): String = when {
        manual -> "enabled manually (until the app is closed)"
        minutesAfterStart == FOREVER -> "always on"
        inInstallWindow(now) -> "first 24 hours after installation (until ${isoFormat.format(Date(installedAt + INSTALL_WINDOW_MS))})"
        now < startedAt + minutesAfterStart * 60_000L -> "first $minutesAfterStart minute(s) after start"
        holds.get() > 0 -> "until the running split has finished"
        else -> "idle (only the first $minutesAfterStart minute(s) after each start)"
    }

    /** Dauer der Protokollierung nach jedem Start (Minuten, [FOREVER] = dauerhaft). Gilt sofort. */
    fun setMinutesAfterStart(context: Context, minutes: Int) {
        minutesAfterStart = if (minutes == FOREVER) FOREVER else minutes.coerceIn(0, 7 * 24 * 60)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_MINUTES, minutesAfterStart).apply()
        if (isActive()) i("Logging after each start: ${if (minutesAfterStart == FOREVER) "always" else "$minutesAfterStart min"}")
    }

    /** Manuell sofort einschalten (bis zum Beenden der App). */
    fun activateNow() {
        manual = true
        i("Logging enabled manually")
    }

    fun deactivateManual() {
        i("Manual logging stopped")
        manual = false
    }

    /** Hält die Protokollierung für die Dauer eines Laufs offen – aber nur, wenn sie beim Start aktiv war. */
    class Hold internal constructor(private var held: Boolean) {
        fun release() { if (held) { held = false; holds.decrementAndGet() } }
    }

    fun holdIfActive(): Hold = if (isActive()) { holds.incrementAndGet(); Hold(true) } else Hold(false)

    // ------------------------------------------------------------------ Schreiben

    fun i(msg: String) = write("INFO ", msg, null)
    fun w(msg: String, t: Throwable? = null) = write("WARN ", msg, t)
    fun e(msg: String, t: Throwable? = null) = write("ERROR", msg, t)

    @Synchronized
    private fun write(level: String, msg: String, t: Throwable?) {
        val now = System.currentTimeMillis()
        if (!isActive(now)) {
            if (wasActive) {
                wasActive = false
                currentFile?.let { runCatching { it.appendText("${tsFormat.format(Date(now))} INFO  Logging paused from now on " +
                    "(the $minutesAfterStart minute(s) after start have passed).\n") } }
            }
            return
        }
        wasActive = true
        val f = ensureFile() ?: return
        val line = buildString {
            append(tsFormat.format(Date(now))).append(' ').append(level).append(' ').append(msg).append('\n')
            if (t != null) append(stack(t).prependIndent("        ")).append('\n')
        }
        runCatching { f.appendText(line) }
    }

    private fun appName(ctx: Context) = runCatching { ctx.getString(R.string.app_name) }.getOrDefault("App")

    private fun ensureFile(): File? {
        currentFile?.let { return it }
        val ctx = appContext ?: return null
        val dir = logDir(ctx)
        val f = File(dir, "debug_${fileFormat.format(Date(startedAt))}.txt")
        currentFile = f
        val pkg = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val rt = Runtime.getRuntime()
        runCatching {
            f.writeText(buildString {
                appendLine("=== ${appName(ctx)} – debug log ===")
                appendLine("App start:     ${isoFormat.format(Date(startedAt))}")
                appendLine("App version:   ${pkg?.versionName} (${BuildConfig.VERSION_CODE}), ${BuildConfig.BUILD_TYPE}")
                appendLine("Installed:     ${if (installedAt > 0) isoFormat.format(Date(installedAt)) else "unknown"}")
                appendLine("Device:        ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
                appendLine("Android:       ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("Memory:        max. ${rt.maxMemory() / (1024 * 1024)} MB")
                appendLine("UI language:   ${AppLanguage.current(ctx)}")
                appendLine("Logging:       ${reasonText()}")
                appendLine("==========================================================")
            })
        }
        dir.listFiles { x -> x.name.startsWith("debug_") && x.name.endsWith(".txt") }
            ?.sortedByDescending { it.name }?.drop(MAX_FILES)?.forEach { it.delete() }
        return f
    }

    fun stack(t: Throwable): String = StringWriter().also { t.printStackTrace(PrintWriter(it)) }.toString()

    /** Absturzbericht – immer, auch wenn die Protokollierung ruht. */
    fun crash(thread: String, t: Throwable) {
        runCatching { e("CRASH in thread $thread", t) }
        val ctx = appContext ?: return
        runCatching {
            File(logDir(ctx), "crash_${fileFormat.format(Date())}.txt").writeText(
                "${appName(ctx)} ${BuildConfig.VERSION_NAME}\n" +
                    "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\n" + stack(t) +
                    "\n\n--- last part of the log ---\n" + (currentFile?.takeIf { it.exists() }?.readText()?.takeLast(20_000) ?: "(logging was paused)")
            )
        }
    }

    fun allLogs(context: Context): List<File> =
        logDir(context).listFiles { x -> x.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun clearOld(context: Context) {
        allLogs(context).filter { it != currentFile }.forEach { it.delete() }
    }
}
