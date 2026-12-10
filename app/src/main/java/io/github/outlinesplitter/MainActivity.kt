package io.github.outlinesplitter

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.outlinesplitter.ui.LanguageScreen
import io.github.outlinesplitter.ui.MainScreen
import io.github.outlinesplitter.ui.PdfSplitTheme

class MainActivity : ComponentActivity() {

    /** Oberfläche immer in der gewählten Sprache (auch Arabisch/Urdu von rechts nach links). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) DebugLog.i("UI opened")
        setContent {
            PdfSplitTheme {
                var chooseLanguage by remember { mutableStateOf(AppLanguage.needsFirstStartChoice(this)) }
                if (chooseLanguage) {
                    LanguageScreen(
                        current = AppLanguage.current(this),
                        onPick = ::changeLanguage,
                        onContinue = { AppLanguage.confirmChoice(this); chooseLanguage = false }
                    )
                } else {
                    MainScreen(onExit = ::exitApp, onLanguage = ::changeLanguage)
                }
            }
        }
    }

    /** Sprache wechseln und die Oberfläche in der neuen Sprache neu aufbauen (Eingaben bleiben erhalten). */
    private fun changeLanguage(code: String) {
        if (code == AppLanguage.current(this)) return
        AppLanguage.set(this, code)
        recreate()
    }

    /** „Beenden“: laufende Verarbeitung abbrechen, Dienst stoppen, App vollständig schließen. */
    private fun exitApp() {
        DebugLog.i("App closed via the Exit button")
        SplitController.requestCancel()
        finishAndRemoveTask()
        // Auf das Ende der laufenden Teildatei warten (max. 10 s), damit keine halbe Datei zurückbleibt.
        val handler = Handler(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000
        val app = applicationContext
        handler.post(object : Runnable {
            override fun run() {
                if (SplitController.state.value.running && System.currentTimeMillis() < deadline) {
                    handler.postDelayed(this, 100)
                    return
                }
                app.stopService(Intent(app, SplitService::class.java))
                NotificationManagerCompat.from(app).cancelAll()
                handler.postDelayed({ Process.killProcess(Process.myPid()) }, 150)
            }
        })
    }

    companion object {
        /** Startet die Verarbeitung im Vordergrunddienst (läuft auch im Hintergrund weiter). */
        fun startProcessing(context: Context) {
            if (!SplitController.tryMarkStarting()) return
            val app = context.applicationContext
            try {
                ContextCompat.startForegroundService(app, Intent(app, SplitService::class.java))
            } catch (e: Exception) {
                DebugLog.e("Service could not be started – processing directly in the app process", e)
                Thread { SplitController.runAll(app) {} }.start()
            }
        }
    }
}
