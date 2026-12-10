package io.github.outlinesplitter

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PdfSplitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
        AppLanguage.install(this)
        DebugLog.i("App started – log: ${DebugLog.reasonText()}; UI language: ${AppLanguage.current(this)}")
        PDFBoxResourceLoader.init(applicationContext)
        SplitService.createChannels(this)
        releaseStalePermissions()

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            DebugLog.crash(t.name, e)
            previous?.uncaughtException(t, e)
        }
    }

    /**
     * Die Eingabeliste lebt nur im Speicher. Freigaben aus früheren Sitzungen werden daher beim Start
     * zurückgegeben – sonst stößt Android irgendwann an sein Limit (128/512) und verwirft ausgerechnet
     * die älteste Freigabe, meist den Standard-Ausgabeordner.
     */
    private fun releaseStalePermissions() {
        val keep = Prefs(this).defaultOutputTree
        var n = 0
        contentResolver.persistedUriPermissions.forEach { perm ->
            if (perm.uri != keep) { Storage.release(this, perm.uri); n++ }
        }
        if (n > 0) DebugLog.i("Released $n file permission(s) from earlier sessions")
    }
}
