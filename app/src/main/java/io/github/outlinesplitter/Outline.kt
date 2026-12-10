package io.github.outlinesplitter

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.util.Collections
import java.util.IdentityHashMap

/** Ein Gliederungspunkt (beliebige Ebene). [id] = Position in Dokumentreihenfolge (Vorordnung), stabil für dieselbe Datei. */
class OutlineNode(
    val id: Int,
    val title: String,
    val depth: Int,          // 0 = oberste Ebene
    var page: Int,           // 0-basiert, -1 = kein auflösbares Seitenziel
    var atTop: Boolean,      // Ziel liegt im oberen Seitenbereich (Seite gehört ganz zu diesem Punkt)
    val parentId: Int
) {
    val children = mutableListOf<OutlineNode>()
    /** Seitenbereich des Punktes einschließlich seiner Unterpunkte: [page, endExc). Leer, wenn endExc <= page. */
    var endExc: Int = -1
    val pageCount get() = if (page >= 0) (endExc - page).coerceAtLeast(0) else 0
    val hasPages get() = pageCount > 0
}

data class OutlineInfo(
    val nodes: List<OutlineNode>,   // Vorordnung
    val roots: List<OutlineNode>,
    val pageCount: Int,
    val maxDepth: Int,              // 1 = nur oberste Ebene
    val warnings: List<String>
)

/** Hilfen auf COS-Ebene (funktionieren unabhängig davon, wie ein Ziel kodiert ist). */
object Cos {
    val DEST: COSName = COSName.DEST
    val D: COSName = COSName.D
    val S: COSName = COSName.S
    val A: COSName = COSName.A
    val GOTO: COSName = COSName.getPDFName("GoTo")
    val NAMES: COSName = COSName.NAMES
    val DESTS: COSName = COSName.DESTS
    val KIDS: COSName = COSName.KIDS
    val FIRST: COSName = COSName.FIRST
    val NEXT: COSName = COSName.NEXT

    fun deref(b: COSBase?): COSBase? = if (b is COSObject) b.getObject() else b

    fun dict(b: COSBase?): COSDictionary? = deref(b) as? COSDictionary
    fun array(b: COSBase?): COSArray? = deref(b) as? COSArray

    fun string(b: COSBase?): String? = when (val x = deref(b)) {
        is COSString -> x.string
        is COSName -> x.name
        else -> null
    }

    /** Eintrag eines Namensbaums; [key] ist das Original-Objekt (Bytes bleiben unverändert). */
    class NameEntry(val key: COSBase, val name: String, val value: COSBase)

    /** Alle Einträge eines Namensbaums (z. B. /Dests, /EmbeddedFiles) in Reihenfolge. */
    fun nameTree(node: COSDictionary?, out: MutableList<NameEntry> = mutableListOf(),
                 seen: MutableSet<COSBase> = Collections.newSetFromMap(IdentityHashMap()), depth: Int = 0): MutableList<NameEntry> {
        if (node == null || depth > 40 || !seen.add(node)) return out
        array(node.getItem(NAMES))?.let { arr ->
            var i = 0
            while (i + 1 < arr.size()) {
                val kRaw = deref(arr.get(i)); val k = string(kRaw); val v = arr.get(i + 1)
                if (kRaw != null && k != null && v != null) out += NameEntry(kRaw, k, v)
                i += 2
            }
        }
        array(node.getItem(KIDS))?.let { kids -> for (k in 0 until kids.size()) nameTree(dict(kids.get(k)), out, seen, depth + 1) }
        return out
    }

    /** Benannte Ziele des Dokuments: Name → Zielarray (aus /Names /Dests und dem alten /Dests-Wörterbuch). */
    fun namedDests(doc: PDDocument): Map<String, COSBase> {
        val map = HashMap<String, COSBase>()
        val cat = doc.documentCatalog.cosObject
        dict(cat.getItem(DESTS))?.let { d -> for (k in d.keySet()) d.getItem(k)?.let { map[k.name] = it } }
        dict(cat.getItem(NAMES))?.let { n -> nameTree(dict(n.getItem(DESTS))).forEach { e -> map[e.name] = e.value } }
        return map
    }

    /** Zielarray aus einem /Dest-Wert (Array, Name/String, Wörterbuch mit /D). */
    fun destArray(value: COSBase?, named: Map<String, COSBase>, depth: Int = 0): COSArray? {
        if (depth > 5) return null
        return when (val v = deref(value)) {
            is COSArray -> v
            is COSString, is COSName -> destArray(named[string(v)], named, depth + 1)
            is COSDictionary -> destArray(v.getItem(D), named, depth + 1)
            else -> null
        }
    }

    /** Ziel einer Gliederungs-/Link-Angabe: /Dest oder /A mit GoTo. */
    fun targetOf(item: COSDictionary): COSBase? {
        item.getItem(DEST)?.let { return it }
        val a = dict(item.getItem(A)) ?: return null
        return if (a.getCOSName(S) == GOTO) a.getItem(D) else null
    }

    /** Seitenindex eines Zielarrays (Seitenobjekt oder – fehlerhaft, aber vorkommend – Seitennummer). */
    fun pageIndex(arr: COSArray?, pageIndex: Map<COSDictionary, Int>): Int {
        if (arr == null || arr.size() == 0) return -1
        return when (val p = deref(arr.get(0))) {
            is COSDictionary -> pageIndex[p] ?: -1
            is COSNumber -> p.intValue()
            else -> -1
        }
    }

    fun pageIndexMap(doc: PDDocument): IdentityHashMap<COSDictionary, Int> {
        val m = IdentityHashMap<COSDictionary, Int>()
        for (i in 0 until doc.numberOfPages) m[doc.getPage(i).cosObject] = i
        return m
    }

    /**
     * Liegt das Ziel im oberen Seitenbereich? Dann beginnt der Punkt mit der Seite selbst.
     * Liegt es weiter unten, beginnt er mitten auf der Seite – die Seite gehört dann auch noch zum vorigen Punkt.
     */
    fun isAtTop(arr: COSArray?, doc: PDDocument, page: Int): Boolean {
        if (arr == null || page !in 0 until doc.numberOfPages) return true
        if (arr.size() < 2) return true
        val type = (deref(arr.get(1)) as? COSName)?.name ?: return true
        val topIdx = when (type) { "XYZ" -> 3; "FitH", "FitBH" -> 2; "FitR" -> 5; else -> return true }
        val top = (deref(if (arr.size() > topIdx) arr.get(topIdx) else null) as? COSNumber)?.floatValue() ?: return true
        if (top <= 0f) return true // 0 steht in manchen Programmen für „unverändert“
        val p = doc.getPage(page)
        if (p.rotation % 180 != 0) return true
        val box = p.cropBox
        val h = box.height
        if (h <= 0f) return true
        return (top - box.lowerLeftY) / h >= 0.80f
    }
}

object OutlineReader {

    fun read(doc: PDDocument, log: (String) -> Unit = {}): OutlineInfo {
        val pageCount = doc.numberOfPages
        val warnings = mutableListOf<String>()
        val nodes = mutableListOf<OutlineNode>()
        val roots = mutableListOf<OutlineNode>()
        val outlines = Cos.dict(doc.documentCatalog.cosObject.getItem(COSName.OUTLINES))
        val first = outlines?.let { Cos.dict(it.getItem(Cos.FIRST)) }
        if (first == null) return OutlineInfo(emptyList(), emptyList(), pageCount, 0, warnings)

        val pageIdx = Cos.pageIndexMap(doc)
        val named = Cos.namedDests(doc)
        val seen = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
        var maxDepth = 0

        fun walk(start: COSDictionary?, depth: Int, parent: OutlineNode?) {
            var item = start
            var guard = 0
            while (item != null && guard++ < 20_000) {
                if (!seen.add(item)) { warnings += Txt.get(R.string.warn_outline_loop); return }
                if (depth > 40) return
                val title = (Cos.string(item.getItem(COSName.TITLE)) ?: "").replace(Regex("\\s+"), " ").trim().ifEmpty { Txt.get(R.string.name_untitled) }
                val arr = Cos.destArray(Cos.targetOf(item), named)
                val page = Cos.pageIndex(arr, pageIdx).takeIf { it in 0 until pageCount } ?: -1
                val node = OutlineNode(nodes.size, title, depth, page, Cos.isAtTop(arr, doc, page), parent?.id ?: -1)
                nodes += node
                if (parent == null) roots += node else parent.children += node
                maxDepth = maxOf(maxDepth, depth + 1)
                walk(Cos.dict(item.getItem(Cos.FIRST)), depth + 1, node)
                item = Cos.dict(item.getItem(Cos.NEXT))
            }
        }
        walk(first, 0, null)
        // Reine Ordner-Punkte (ohne eigenes Ziel) beginnen dort, wo ihr erster Unterpunkt mit Seite beginnt
        for (n in nodes.reversed()) if (n.page < 0) {
            n.children.firstOrNull { it.page >= 0 }?.let { c -> n.page = c.page; n.atTop = c.atTop }
        }
        // Punkte, die auch nach dem Ordner-Ersatz kein Seitenziel haben
        nodes.filter { it.page < 0 }.forEach { warnings += Txt.get(R.string.warn_no_target, Txt.iso(it.title)) }
        computeRanges(nodes, pageCount)
        log("Outline: ${nodes.size} items, $maxDepth level(s), ${nodes.count { it.page < 0 }} without page target")
        return OutlineInfo(nodes, roots, pageCount, maxDepth, warnings)
    }

    /**
     * Seitenbereich je Punkt (einschließlich Unterpunkte): von seiner Seite bis zum nächsten Punkt, der weder
     * Unterpunkt noch übergeordneter Punkt ist. Beginnt dieser mitten auf der Seite, gehört die Seite zu beiden.
     */
    fun computeRanges(nodes: List<OutlineNode>, pageCount: Int, sharePages: Boolean = true) {
        val byId = nodes.associateBy { it.id }
        // Unterbaum-Ende in Vorordnung: Nachfahren von X haben ids in (X.id, subtreeEnd)
        val subtreeEnd = IntArray(nodes.size)
        for (n in nodes.reversed()) subtreeEnd[n.id] = (n.children.lastOrNull()?.let { subtreeEnd[it.id] } ?: (n.id + 1))
        fun isAncestor(a: OutlineNode, x: OutlineNode): Boolean {
            var p = x.parentId
            while (p >= 0) { if (p == a.id) return true; p = byId[p]?.parentId ?: -1 }
            return false
        }
        for (x in nodes) {
            if (x.page < 0) { x.endExc = -1; continue }
            var end = pageCount
            for (n in nodes) {
                if (n.page < 0 || n === x) continue
                if (n.id in (x.id + 1) until subtreeEnd[x.id]) continue // Unterpunkt
                if (isAncestor(n, x)) continue
                if (n.page > x.page || (n.page == x.page && n.id > x.id)) {
                    val b = if (!sharePages || n.atTop) n.page else n.page + 1
                    if (b < end) end = b
                }
            }
            x.endExc = end
        }
    }
}

/** Ein zu schreibender Teil. [pages] = Originalseiten (0-basiert, aufsteigend, ohne Doppelte). */
data class PartPlan(
    val fileName: String,
    val title: String,
    val pages: IntArray,
    val outlineIds: List<Int> = emptyList()
) {
    val firstPage get() = pages.firstOrNull() ?: 0
}

object SplitPlanner {

    /** Ganzes PDF an allen Punkten bis zur Ebene [level] (1 = oberste) aufteilen. */
    fun byLevel(info: OutlineInfo, level: Int, sharePages: Boolean, warnings: MutableList<String>): List<PartPlan> {
        val units = info.nodes.filter { it.depth < level && it.page >= 0 }
            .sortedWith(compareBy({ it.page }, { it.id }))
        if (units.isEmpty()) return emptyList()
        val total = info.pageCount
        // erst Bereiche bestimmen, dann ohne Lücken nummerieren
        val ranges = units.mapIndexed { i, u ->
            val next = units.getOrNull(i + 1)
            val end = if (next == null) total else if (!sharePages || next.atTop) next.page else next.page + 1
            u to end
        }
        ranges.filter { (u, end) -> end <= u.page }.forEach { (u, _) ->
            warnings += Txt.get(R.string.warn_same_page, Txt.iso(u.title))
        }
        val usable = ranges.filter { (u, end) -> end > u.page }
        val digits = usable.size.toString().length.coerceAtLeast(3)
        val parts = mutableListOf<PartPlan>()
        val first = units.first()
        if (first.page > 0) {
            val end = if (!sharePages || first.atTop) first.page else first.page + 1
            val front = Txt.get(R.string.name_front_matter)
            parts += PartPlan("${"0".repeat(digits)} ${PdfOutlineSplitter.sanitizeFileName(front)}.pdf", front, (0 until end).toList().toIntArray())
            warnings += Txt.get(R.string.warn_front_matter, 1, first.page, front)
        }
        usable.forEachIndexed { i, (u, end) ->
            val number = String.format(java.util.Locale.ROOT, "%0${digits}d", i + 1)
            parts += PartPlan("$number ${PdfOutlineSplitter.sanitizeFileName(u.title)}.pdf", u.title,
                (u.page until end).toList().toIntArray(), listOf(u.id))
        }
        return parts
    }

    /** Ausgewählte Gliederungspunkte (je mit Unterpunkten) – einzeln oder zusammengefasst in eine Datei. */
    fun bySelection(info: OutlineInfo, ids: Collection<Int>, merge: Boolean, baseName: String, warnings: MutableList<String>): List<PartPlan> {
        val selected = info.nodes.filter { it.id in ids }
        val usable = selected.filter { it.hasPages }
        selected.filter { !it.hasPages }.forEach {
            warnings += Txt.get(R.string.warn_skipped, Txt.iso(it.title))
        }
        if (usable.isEmpty()) return emptyList()
        val digits = info.nodes.size.toString().length.coerceAtLeast(3)
        if (merge && usable.size > 1) {
            val pages = sortedSetOf<Int>()
            usable.forEach { n -> for (p in n.page until n.endExc) pages += p }
            val title = usable.joinToString(" + ") { it.title }
            return listOf(PartPlan("${PdfOutlineSplitter.sanitizeFileName(Txt.get(R.string.name_selection, baseName, usable.size.toString()))}.pdf",
                title, pages.toIntArray(), usable.map { it.id }))
        }
        return usable.map { n ->
            val number = String.format(java.util.Locale.ROOT, "%0${digits}d", n.id + 1)
            PartPlan("$number ${PdfOutlineSplitter.sanitizeFileName(n.title)}.pdf", n.title,
                (n.page until n.endExc).toList().toIntArray(), listOf(n.id))
        }
    }
}

/** Seitenbezug in Anhang-Beschreibungen („p. 8“, „S. 12“, „Seite 3“, „page 40“; zuerst als gedruckte Seitenzahl). */
object Attachments {
    private val PAGE_REF = Regex("(?i)(?<![\\p{L}\\d])(?:p|pp|pg|pag|page|pages|s|seite|seiten)\\.?\\s?(\\d{1,4})(?!\\d)")

    fun pageRef(desc: String, labels: Array<String>?, pageCount: Int): Int {
        val m = PAGE_REF.find(desc) ?: return -1
        val num = m.groupValues[1]
        labels?.indexOfFirst { it == num }?.takeIf { it >= 0 }?.let { return it }
        val n = num.toIntOrNull() ?: return -1
        return if (n in 1..pageCount) n - 1 else -1
    }
}
