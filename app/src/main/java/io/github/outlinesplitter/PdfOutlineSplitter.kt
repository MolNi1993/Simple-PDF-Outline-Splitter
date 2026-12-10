package io.github.outlinesplitter

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException

/** Eine erzeugte Teildatei. */
data class SplitFile(
    val fileName: String,
    val title: String,
    val pageCount: Int,
    val firstPage: Int, // 1-basiert
    val stats: PartStats? = null
)

data class SplitOutcome(
    val files: List<SplitFile>,
    val warnings: List<String>,
    val totalPages: Int,
    val inputBytes: Long = 0,
    val outputBytes: Long = 0
)

enum class SplitMode { WHOLE, SELECTION }

/**
 * @param level      Ganzes PDF: aufteilen an allen Punkten bis zu dieser Ebene (1 = oberste)
 * @param selection  Auswahlmodus: ids der Gliederungspunkte ([OutlineNode.id])
 * @param merge      Auswahlmodus: alle gewählten Punkte in eine Datei
 */
data class SplitRequest(
    val mode: SplitMode = SplitMode.WHOLE,
    val level: Int = 1,
    val selection: Set<Int> = emptySet(),
    val merge: Boolean = false,
    val baseName: String = "PDF"
)

/**
 * Teilt ein PDF anhand seiner Gliederung auf (beliebige Ebene oder ausgewählte Punkte).
 * Reine Logik ohne Android-Kontext, damit sie auch im JVM-Test läuft.
 */
class PdfOutlineSplitter(
    private val tempDir: File? = null,
    private val log: (String) -> Unit = {}
) {
    private fun memory() = if (tempDir != null) MemoryUsageSetting.setupMixed(16L * 1024 * 1024).setTempDir(tempDir)
    else MemoryUsageSetting.setupMainMemoryOnly()

    /** Gliederung einer Datei lesen (für die Auswahl in der Oberfläche). */
    fun readOutline(file: File, sharePages: Boolean = true): OutlineInfo =
        PDDocument.load(file, memory()).use { doc ->
            OutlineReader.read(doc, log).also { OutlineReader.computeRanges(it.nodes, it.pageCount, sharePages) }
        }

    fun split(
        input: () -> InputStream,
        request: SplitRequest,
        options: SplitOptions,
        reserveNames: (List<String>) -> List<String> = { it },
        openOutput: (fileName: String) -> OutputStream,
        onProgress: (fraction: Float, detail: String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
        onPartFailed: (fileName: String) -> Unit = {}
    ): SplitOutcome {
        val warnings = mutableListOf<String>()
        onProgress(0f, Txt.get(R.string.detail_reading))
        // Quelle als Datei: PDFBox liest dann wahlfrei, statt alles in den Speicher zu laden;
        // jeder Teil wird aus dieser Datei frisch geladen.
        val src = File.createTempFile("src_", ".pdf", tempDir)
        try {
            val t0 = System.currentTimeMillis()
            input().use { inp -> src.outputStream().use { inp.copyTo(it, 256 * 1024) } }
            val inBytes = src.length()
            log("Source: ${inBytes / 1024} KB copied in ${System.currentTimeMillis() - t0} ms")
            // Jeder Teil lädt die Quelle neu; PDFBox legt dabei Zwischendaten ungefähr in Quellgröße an
            val dir = tempDir ?: src.parentFile
            if (dir != null && dir.usableSpace in 1 until (inBytes * 13 / 10 + 50L * 1024 * 1024)) {
                throw IOException(Txt.get(R.string.err_low_space, dir.usableSpace / (1024 * 1024), (inBytes * 13 / 10) / (1024 * 1024) + 50))
            }
            if (isCancelled()) throw CancellationException("cancelled")

            val info = readOutline(src, options.sharePages)
            warnings += info.warnings.take(20)
            onProgress(0.04f, Txt.get(R.string.detail_outline_read))
            if (info.nodes.isEmpty()) throw IOException(Txt.get(R.string.err_no_outline))
            if (info.nodes.none { it.page >= 0 }) throw IOException(Txt.get(R.string.err_no_targets))
            info.nodes.forEach { n ->
                log("  ${"  ".repeat(n.depth)}[${n.id + 1}] ${n.title} → " +
                    (if (n.page >= 0) "p. ${n.page + 1}${if (n.atTop) "" else " (middle)"}, range ${n.page + 1}–${n.endExc}" else "no target"))
            }

            val plan = when (request.mode) {
                SplitMode.WHOLE -> SplitPlanner.byLevel(info, request.level.coerceAtLeast(1), options.sharePages, warnings)
                SplitMode.SELECTION -> SplitPlanner.bySelection(info, request.selection, request.merge, request.baseName, warnings)
            }
            if (plan.isEmpty()) throw IOException(
                if (request.mode == SplitMode.SELECTION) Txt.get(R.string.err_sel_no_pages)
                else Txt.get(R.string.err_no_targets)
            )
            log("Plan: ${plan.size} file(s) – " + plan.joinToString("; ") { "${it.fileName}: p. ${rangeText(it.pages)}" })

            val names = reserveNames(plan.map { it.fileName })
            // Seite → erste Teildatei, die sie enthält (für Links zwischen den Teilen)
            val cross = HashMap<Int, Pair<String, Int>>()
            plan.forEachIndexed { i, part -> part.pages.forEachIndexed { n, o -> cross.putIfAbsent(o, names[i] to n) } }

            val writer = PartWriter(src, tempDir, options, log)
            val weights = plan.map { it.pages.size.toDouble() + 2.0 }
            val totalW = weights.sum()
            var doneW = 0.0
            val results = mutableListOf<SplitFile>()
            var outBytes = 0L
            plan.forEachIndexed { i, part ->
                if (isCancelled()) throw CancellationException("cancelled")
                val name = names[i]
                val detail = Txt.get(R.string.detail_part, i + 1, plan.size, Txt.iso(part.title))
                fun report(f: Double) = onProgress((0.05 + 0.95 * (doneW + f * weights[i]) / totalW).toFloat(), detail)
                report(0.0)
                val estimate = (inBytes.toDouble() * part.pages.size / info.pageCount).coerceAtLeast(64_000.0)
                val tp = System.currentTimeMillis()
                var counter: CountingStream? = null
                val stats = try {
                    openOutput(name).use { raw ->
                        val c = CountingStream(raw) { written -> report(0.15 + 0.85 * (written / estimate).coerceAtMost(0.98)) }
                        counter = c
                        writer.write(part.pages, c, { p -> if (p in part.pages) null else cross[p] }, firstPart = i == 0, isCancelled = isCancelled)
                            .also { c.flush() }
                    }
                } catch (t: Throwable) {
                    log("  Part file incomplete, removing it: $name (${t.message})")
                    onPartFailed(name)
                    throw t
                }
                stats.bytes = counter?.count ?: 0
                outBytes += stats.bytes
                doneW += weights[i]
                report(0.0)
                results += SplitFile(name, part.title, part.pages.size, part.firstPage + 1, stats)
                log("  written: $name – ${part.pages.size} p. (${rangeText(part.pages)}), ${stats.bytes / 1024} KB in " +
                    "${System.currentTimeMillis() - tp} ms; ${stats.summary()}")
            }
            onProgress(1f, Txt.get(R.string.detail_done))
            log("Sum of parts: ${outBytes / 1024} KB (original ${inBytes / 1024} KB, factor ${"%.2f".format(java.util.Locale.ROOT, outBytes.toDouble() / inBytes.coerceAtLeast(1))})")
            return SplitOutcome(results, warnings, info.pageCount, inBytes, outBytes)
        } finally {
            src.delete()
        }
    }

    private class CountingStream(out: OutputStream, val onWrite: (Long) -> Unit) : FilterOutputStream(out) {
        var count = 0L
        private var lastReport = 0L
        override fun write(b: Int) { out.write(b); bump(1) }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); bump(len.toLong()) }
        private fun bump(n: Long) {
            count += n
            if (count - lastReport > 256 * 1024) { lastReport = count; onWrite(count) }
        }
        override fun close() { /* Ziel schließt der Aufrufer */ flush() }
    }

    companion object {
        fun sanitizeFileName(rawTitle: String): String {
            var s = rawTitle.trim()
                .replace(Regex("""[\u0000-\u001F|:/*?<>"\\]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimEnd('.')
            if (s.isEmpty()) s = Txt.get(R.string.name_chapter)
            if (s.length > 120) s = s.substring(0, 120).trim()
            return s
        }

        /** „17–33“ bzw. „17–20, 25–30“ (1-basiert). */
        fun rangeText(pages: IntArray): String {
            if (pages.isEmpty()) return "–"
            val out = mutableListOf<String>()
            var s = pages[0]; var prev = pages[0]
            for (i in 1..pages.size) {
                val p = pages.getOrNull(i)
                if (p != null && p == prev + 1) { prev = p; continue }
                out += if (s == prev) "${s + 1}" else "${s + 1}–${prev + 1}"
                if (p != null) { s = p; prev = p }
            }
            return out.joinToString(", ")
        }
    }
}
