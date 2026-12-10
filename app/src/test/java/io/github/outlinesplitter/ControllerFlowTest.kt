package io.github.outlinesplitter

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Gesamter Ablauf: Eingaben ergänzen, Ausgabe in den Eingabeordner, Unterordner, zweiter Lauf ohne Überschreiben. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ControllerFlowTest {
    @Test
    fun fullRunWritesIntoInputFolder() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        DebugLog.init(ctx)
        DebugLog.activateNow()
        AppLanguage.set(ctx, "en")
        Storage.fileAccessOverride = true
        val dir = File("build/flow-test").apply { deleteRecursively(); mkdirs() }
        val src = File(dir, "Test.pdf")
        File(javaClass.classLoader!!.getResource("Test.pdf")!!.toURI()).copyTo(src)

        SplitController.setStateForTest(UiState())
        val input = InputPdf(Uri.fromFile(src), "Test.pdf", src.length(), InputOrigin.SINGLE)
        assertEquals(1 to 0, SplitController.addInputs(listOf(input)))
        assertEquals(0 to 1, SplitController.addInputs(listOf(input))) // ergänzt, keine Dubletten

        repeat(2) {
            assertTrue(SplitController.tryMarkStarting())
            val ticks = mutableListOf<RunProgress>()
            SplitController.runAll(ctx) { ticks += it }
            val r = SplitController.state.value.results[input.key]!!
            assertEquals(r.error, ResultStatus.OK, r.status)
            assertEquals(7, r.parts.size)
            assertEquals(1f, ticks.last().fraction, 0.001f)
            assertTrue(ticks.last().finishedAt != null)
            assertEquals("Done", ticks.last().detail)
            println("Run ${it + 1}: ${r.location} -> ${r.parts.map { p -> p.fileName }}")
        }
        val out = File(dir, "Test")
        val names = out.list()!!.sorted()
        println(names)
        assertEquals(14, names.size) // zweiter Lauf überschreibt nicht, sondern hängt „ (2)“ an
        val second = SplitController.state.value.results[input.key]!!.parts
        assertTrue(second.all { it.fileName.endsWith(" (2).pdf") })
        // Protokoll ist auf Englisch, unabhängig von der Oberflächensprache
        val log = File(DebugLog.currentFile!!.path).readText()
        assertTrue(log.contains("──────── Start: 1 PDF(s)"))
        assertTrue(log.contains("OK: 7 part file(s)"))
        println(log)
    }
}
