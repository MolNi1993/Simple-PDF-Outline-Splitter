package io.github.outlinesplitter

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Aufteil-Engine: Test.pdf (synthetisch, erzeugt mit tools/make_test_pdf.py), Edge.pdf (Sonderfälle) und
 * optional ein großes eigenes PDF (Umgebungsvariable BIG_PDF).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SplitEngineTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before fun language() = AppLanguage.set(ctx, "en")

    private fun res(name: String) = File(javaClass.classLoader!!.getResource(name)!!.toURI())

    private fun run(src: File, out: File, request: SplitRequest, options: SplitOptions = SplitOptions()): SplitOutcome {
        out.deleteRecursively(); out.mkdirs()
        val outcome = PdfOutlineSplitter(tempDir = File("build/tmp").apply { mkdirs() }, log = ::println).split(
            input = { src.inputStream() },
            request = request,
            options = options,
            reserveNames = { it },
            openOutput = { name -> File(out, name).outputStream() }
        )
        outcome.warnings.forEach { println("WARNING: $it") }
        return outcome
    }

    @Test
    fun topLevel() {
        val o = run(res("Test.pdf"), File("build/split-test/level1"), SplitRequest())
        assertEquals(listOf(2, 3, 2, 21, 35, 36, 1), o.files.map { it.pageCount })
        assertEquals("000 Front matter.pdf", o.files[0].fileName)
        assertEquals("001 01. Introduction.pdf", o.files[1].fileName)
        assertEquals(100, o.files.sumOf { it.pageCount })
        // Link im Inhaltsverzeichnis (Vorspann) zeigt in die Teildatei von Kapitel 4
        assertEquals(1, o.files[0].stats!!.linksToOtherParts)
        // Formularfelder auf S. 30 und S. 51 bleiben im Teil von Kapitel 4
        assertEquals(2, o.files[4].stats!!.formFields)
        assertTrue("Teile zusammen höchstens 1,5× so groß wie das Original", o.outputBytes < o.inputBytes * 1.5)
    }

    @Test
    fun frontMatterNameFollowsLanguage() {
        AppLanguage.set(ctx, "de")
        val o = run(res("Test.pdf"), File("build/split-test/level1-de"), SplitRequest())
        assertEquals("000 Vorspann.pdf", o.files[0].fileName)
        AppLanguage.set(ctx, "fr")
        val f = run(res("Test.pdf"), File("build/split-test/level1-fr"), SplitRequest())
        assertEquals("000 Pages liminaires.pdf", f.files[0].fileName)
    }

    @Test
    fun secondLevel() {
        val o = run(res("Test.pdf"), File("build/split-test/level2"), SplitRequest(level = 2))
        assertEquals(listOf(2, 3, 2, 11, 10, 17, 18, 36, 1), o.files.map { it.pageCount })
        assertEquals(100, o.files.sumOf { it.pageCount })
        // Kapitel 3 und 4 beginnen auf derselben Seite wie ihr erster Unterpunkt → keine eigene Datei, aber Hinweis
        assertEquals(2, o.warnings.count { it.contains("no pages of its own") })
    }

    @Test
    fun selectionSeparateAndMerged() {
        val src = res("Test.pdf")
        val info = PdfOutlineSplitter().readOutline(src)
        val ids = info.nodes.filter { it.title.startsWith("3.2 ") || it.title.startsWith("04.") }.map { it.id }.toSet()
        assertEquals(2, ids.size)
        val a = run(src, File("build/split-test/sel"), SplitRequest(SplitMode.SELECTION, selection = ids, baseName = "Test"))
        assertEquals(listOf(10, 35), a.files.map { it.pageCount })
        val b = run(src, File("build/split-test/merged"), SplitRequest(SplitMode.SELECTION, selection = ids, merge = true, baseName = "Test"))
        assertEquals(1, b.files.size)
        assertEquals(45, b.files[0].pageCount)
        assertEquals("Test – selection (2 entries).pdf", b.files[0].fileName)
    }

    /** Sonderfälle (Ordner-Punkte, Ziele als Nummer, Web-Punkte, Optionsfelder, Datenfelder …). */
    @Test
    fun edgeCases() {
        val src = res("Edge.pdf")
        val info = PdfOutlineSplitter().readOutline(src)
        val byTitle = info.nodes.associateBy { it.title }
        assertEquals(0, byTitle["Teil A"]!!.page)          // Ordner übernimmt Seite des ersten Unterpunkts
        assertEquals(3, byTitle["B"]!!.page)               // einelementiges Ziel
        assertEquals(4, byTitle["C"]!!.page)               // Ziel als Seitennummer
        val o = run(src, File("build/split-test/edge"), SplitRequest(level = 1))
        assertEquals(listOf(3, 1, 2), o.files.map { it.pageCount })
    }

    /** Optional: eigenes großes PDF (BIG_PDF=/pfad/datei.pdf) – prüft Seitensumme und Größe der Teile. */
    @Test
    fun bigPdfIfGiven() {
        val src = System.getenv("BIG_PDF")?.let(::File)?.takeIf { it.exists() }
        assumeTrue(src != null)
        val info = PdfOutlineSplitter().readOutline(src!!)
        val o = run(src, File("build/split-test/big"), SplitRequest(level = 1))
        assertTrue(o.files.sumOf { it.pageCount } >= info.pageCount)
        println("Sum ${o.outputBytes} / original ${o.inputBytes}")
        assertTrue("Teile zusammen höchstens 1,5× so groß wie das Original", o.outputBytes < o.inputBytes * 1.5)
    }
}
