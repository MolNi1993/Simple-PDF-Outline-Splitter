package io.github.outlinesplitter

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import io.github.outlinesplitter.ui.LanguageScreen
import io.github.outlinesplitter.ui.MainScreen
import io.github.outlinesplitter.ui.PdfSplitTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rendert die Oberfläche in typischen Zuständen und allen 11 Sprachen als PNG (build/screens/<sprache>/).
 * Alle Bilder haben dieselbe Größe (1200 × 2640 px). Beispieldaten sind frei erfunden.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h880dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private var lang by mutableStateOf("en")
    private var screen by mutableStateOf("main")

    /** Inhalt in der Sprache [code] (wie MainActivity.attachBaseContext, nur ohne Neustart der Activity). */
    @Composable
    private fun Localized(code: String, content: @Composable () -> Unit) {
        val base = LocalContext.current
        val ctx = remember(code) {
            val localized = AppLanguage.wrap(base, code)
            // Activity bleibt in der Kette (für Dateiauswahl-Launcher), nur Ressourcen in der Testsprache
            object : ContextWrapper(base) {
                override fun getResources() = localized.resources
                override fun getAssets() = localized.assets
            }
        }
        val cfg = ctx.resources.configuration
        CompositionLocalProvider(
            LocalContext provides ctx,
            LocalConfiguration provides cfg,
            LocalLayoutDirection provides if (cfg.layoutDirection == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr,
            content = content
        )
    }

    private fun start() {
        rule.setContent {
            Localized(lang) {
                PdfSplitTheme {
                    if (screen == "language") LanguageScreen(lang, onPick = { lang = it }, onContinue = {})
                    else MainScreen(onExit = {})
                }
            }
        }
        rule.waitForIdle()
    }

    private fun setLanguage(code: String) {
        AppLanguage.set(app, code) // Texte außerhalb von Compose (Ablauf, Zahlenformat)
        lang = code
        rule.waitForIdle()
    }

    private fun save(dir: String, name: String, bmp: Bitmap) {
        val d = File("build/screens/$dir").apply { mkdirs() }
        File(d, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shootView(dir: String, name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        save(dir, name, bmp)
    }

    private fun show(state: UiState) {
        SplitController.setStateForTest(state)
        rule.waitForIdle()
    }

    // ---------------------------------------------------------------- Beispieldaten (erfunden)

    private fun folderLabel() = Txt.get(R.string.storage_internal) + "/Documents"
    private val folder = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments")
    private fun pdf(name: String, size: Long) = InputPdf(
        Uri.parse("content://x/$name"), name, size, InputOrigin.FOLDER, folderTree = folder, folderLabel = folderLabel()
    )

    private fun sampleOutline(): OutlineInfo {
        val spec = mutableListOf(0 to ("Preface" to 4), 0 to ("Contents" to 9))
        val chapters = listOf("Getting started", "Planning", "Working with data", "Reports", "Troubleshooting")
        val sections = listOf("Overview", "Step by step", "Examples", "Exercises")
        val starts = listOf(14, 58, 102, 151, 196)
        for (c in chapters.indices) {
            spec += 0 to ("${c + 1}. ${chapters[c]}" to starts[c])
            for (s in sections.indices) spec += 1 to ("${c + 1}.${s + 1} ${sections[s]}" to starts[c] + s * 11)
        }
        spec += 0 to ("Solutions" to 236)
        val nodes = mutableListOf<OutlineNode>(); val roots = mutableListOf<OutlineNode>()
        var lastTop: OutlineNode? = null
        spec.forEachIndexed { i, (d, tp) ->
            val n = OutlineNode(i, tp.first, d, tp.second, true, if (d == 0) -1 else lastTop!!.id)
            nodes += n
            if (d == 0) { roots += n; lastTop = n } else lastTop!!.children += n
        }
        OutlineReader.computeRanges(nodes, 248)
        return OutlineInfo(nodes, roots, 248, 2, emptyList())
    }

    private fun selectionState(): UiState {
        val book = pdf("Handbook.pdf", 12_400_000)
        val info = sampleOutline()
        val sel = info.nodes.filter { it.title.startsWith("1.2 ") || it.title.startsWith("3. ") }.map { it.id }.toSet()
        return UiState(inputs = listOf(book), mode = SplitMode.SELECTION, activeKey = book.key,
            outlines = mapOf(book.key to OutlineState.Loaded(info)), selections = mapOf(book.key to sel))
    }

    private fun runningState(): UiState {
        val inputs = listOf(pdf("Handbook.pdf", 12_400_000), pdf("Workbook.pdf", 8_900_000))
        val now = System.currentTimeMillis()
        return UiState(inputs = inputs, running = true, mode = SplitMode.WHOLE, level = 2,
            progress = RunProgress(0.37f, now - 21_000, 0, 2, "Handbook.pdf",
                Txt.get(R.string.detail_part, 11, 26, "3.2 Step by step")))
    }

    private fun finishedState(): UiState {
        val input = pdf("Handbook.pdf", 12_400_000)
        val now = System.currentTimeMillis()
        fun st(b: Long, a: Int, f: Int) = PartStats(annotations = a, formFields = f, bytes = b)
        val front = Txt.get(R.string.name_front_matter)
        val parts = listOf(
            SplitFile("000 $front.pdf", front, 4, 1, st(148_000, 0, 0)),
            SplitFile("001 Preface.pdf", "", 5, 5, st(76_000, 0, 0)),
            SplitFile("002 Contents.pdf", "", 5, 10, st(90_000, 24, 0)),
            SplitFile("003 1. Getting started.pdf", "", 44, 15, st(2_300_000, 120, 40)),
            SplitFile("004 2. Planning.pdf", "", 44, 59, st(1_900_000, 96, 32)),
            SplitFile("005 3. Working with data.pdf", "", 49, 103, st(2_600_000, 140, 51)),
        )
        return UiState(inputs = listOf(input), mode = SplitMode.WHOLE,
            progress = RunProgress(1f, now - 8_400, 0, 1, "Handbook.pdf", Txt.get(R.string.detail_done), finishedAt = now),
            results = mapOf(input.key to FileResult(input, ResultStatus.OK, parts, location = folderLabel() + "/Handbook",
                durationMs = 8_400, inputBytes = 12_400_000, outputBytes = 11_650_000)))
    }

    // ---------------------------------------------------------------- Bilder

    @Test
    fun allLanguages() {
        start()
        for (code in AppLanguage.codes) {
            setLanguage(code)
            show(UiState()); show(UiState()) // loadSettings() beim ersten Aufbau überschreibt den Modus
            shootView(code, "1_start")
            show(selectionState()); shootView(code, "2_select")
            show(runningState()); shootView(code, "3_running")
            show(finishedState()); shootView(code, "4_finished")
        }
    }

    @Test
    fun firstStartLanguageScreen() {
        screen = "language"
        start()
        for (code in AppLanguage.codes) {
            setLanguage(code)
            shootView(code, "0_language")
        }
    }

    @Test @Config(qualifiers = "+night")
    fun dark() {
        start()
        setLanguage("de")
        show(selectionState()); show(selectionState())
        shootView("de", "5_select_dark")
    }

    /**
     * Einstellungen über das Menü öffnen, Sprachliste aufklappen und den Dialog aufnehmen.
     * Menü und Dialoge sind eigene Fenster mit dem Kontext der Activity – deshalb wird die Sprache hier
     * wie in der App für die ganze Activity gesetzt (Qualifier), nicht nur für den Inhalt.
     */
    private fun settingsDialog(code: String) {
        lang = code
        start()
        setLanguage(code)
        show(UiState()); show(UiState())
        val ctx = AppLanguage.wrap(app, code)
        rule.onNodeWithContentDescription(ctx.getString(R.string.menu)).performClick()
        rule.onNodeWithText(ctx.getString(R.string.menu_settings)).performClick()
        rule.onNodeWithText(ctx.getString(R.string.language_title)).performClick()
        rule.waitForIdle()
        // Liste aufgeklappt (in der Kopfzeile steht nur die aktuelle Sprache)
        rule.onNodeWithText(if (code == "ru") "Deutsch" else "Русский").assertExists()
        rule.onNode(isDialog()).assertExists()
        // Bildschirm + abgedunkelter Hintergrund + Dialogfenster (wie auf dem Gerät)
        val wmg = Class.forName("android.view.WindowManagerGlobal")
        val instance = wmg.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val views = wmg.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
        val main = rule.activity.window.decorView
        val dialog = views.last { it !== main }
        val bmp = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        main.draw(c)
        c.drawColor(android.graphics.Color.argb(0x66, 0, 0, 0))
        c.save()
        c.translate((main.width - dialog.width) / 2f, (main.height - dialog.height) / 2f)
        dialog.draw(c)
        c.restore()
        save(code, "6_settings", bmp)
        rule.onNodeWithText(ctx.getString(R.string.btn_close)).performClick()
        rule.waitForIdle()
    }

    @Test @Config(qualifiers = "en-w400dp-h880dp-xxhdpi") fun settingsEn() = settingsDialog("en")
    @Test @Config(qualifiers = "de-w400dp-h880dp-xxhdpi") fun settingsDe() = settingsDialog("de")
    @Test @Config(qualifiers = "fr-w400dp-h880dp-xxhdpi") fun settingsFr() = settingsDialog("fr")
    @Test @Config(qualifiers = "ru-w400dp-h880dp-xxhdpi") fun settingsRu() = settingsDialog("ru")
    @Test @Config(qualifiers = "zh-w400dp-h880dp-xxhdpi") fun settingsZh() = settingsDialog("zh")
    @Test @Config(qualifiers = "hi-w400dp-h880dp-xxhdpi") fun settingsHi() = settingsDialog("hi")
    @Test @Config(qualifiers = "ar-w400dp-h880dp-xxhdpi") fun settingsAr() = settingsDialog("ar")

    @After fun clear() = SplitController.setStateForTest(UiState())
}
