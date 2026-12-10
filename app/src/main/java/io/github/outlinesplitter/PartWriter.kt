package io.github.outlinesplitter

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSBoolean
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNull
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDPageLabelRange
import com.tom_roush.pdfbox.pdmodel.common.PDPageLabels
import java.io.File
import java.io.OutputStream
import java.util.Collections
import java.util.IdentityHashMap

/** Einstellungen, die beim Schreiben der Teile gelten. */
data class SplitOptions(
    /** Beginnt ein Punkt mitten auf einer Seite, gehört diese Seite zu beiden Teilen. */
    val sharePages: Boolean = true,
    /** Originale Seitenzahlen als Seitenbezeichnung (gedruckte Seitenzahl) übernehmen. */
    val keepPageNumbers: Boolean = true,
    /** Dokument-Anhänge ohne Seitenbezug in jede Teildatei (sonst nur in die erste). */
    val attachmentsInEveryPart: Boolean = true,
    /** Verlustfrei verkleinern: reine Text-Kodierung (ASCII85/ASCIIHex) vor der eigentlichen Kompression entfernen. */
    val stripAsciiEncoding: Boolean = true
)

/** Was beim Schreiben eines Teils übernommen bzw. angepasst wurde (für Protokoll und Anzeige). */
data class PartStats(
    var annotations: Int = 0,
    var formFields: Int = 0,
    var outlineItems: Int = 0,
    var linksInternal: Int = 0,
    var linksToOtherParts: Int = 0,
    var linksDeactivated: Int = 0,
    var attachments: Int = 0,
    var namedDests: Int = 0,
    var danglingRemoved: Int = 0,
    var reencoded: Int = 0,
    var savedBytes: Long = 0,
    var bytes: Long = 0
) {
    fun summary() = buildString {
        append("$annotations annotations, $formFields form fields, $outlineItems outline items")
        if (attachments > 0) append(", $attachments attachments")
        if (linksInternal + linksToOtherParts + linksDeactivated > 0)
            append(", links: $linksInternal internal, $linksToOtherParts to other parts, $linksDeactivated without target")
    }
}

/**
 * Schreibt einen Teil eines PDFs so, dass alle Funktionen erhalten bleiben (Anmerkungen samt eigener Daten anderer Apps,
 * Formular, Gliederung, Links, Anhänge, Ebenen, Metadaten, Seitenbezeichnungen) – und nichts vom Rest mitgeschleppt wird.
 *
 * Vorgehen: die vollständige Quelle frisch laden, nur die Seiten des Teils behalten und danach jeden Verweis auf
 * entfernte Seiten bereinigen. Ein abschließender Durchlauf über alle erreichbaren Objekte entfernt übrig gebliebene
 * Verweise – sonst würden über sie die übrigen Seiten (samt Bildern) wieder in die Datei gelangen.
 */
class PartWriter(
    private val source: File,
    private val tempDir: File?,
    private val options: SplitOptions,
    private val log: (String) -> Unit
) {
    private fun memory() = if (tempDir != null) MemoryUsageSetting.setupMixed(16L * 1024 * 1024).setTempDir(tempDir)
    else MemoryUsageSetting.setupMainMemoryOnly()

    /**
     * @param keep        Originalseiten des Teils (aufsteigend)
     * @param crossTarget Originalseite → (Dateiname, Seite im anderen Teil) für Links in andere Teile dieses Laufs
     */
    fun write(
        keep: IntArray,
        out: OutputStream,
        crossTarget: (Int) -> Pair<String, Int>?,
        firstPart: Boolean,
        isCancelled: () -> Boolean = { false }
    ): PartStats {
        val stats = PartStats()
        PDDocument.load(source, memory()).use { doc ->
            if (doc.isEncrypted) {
                doc.isAllSecurityToBeRemoved = true
                log("    Source is encrypted (permissions only) – part is saved without encryption")
            }
            val cat = doc.documentCatalog.cosObject
            val total = doc.numberOfPages
            val allPages = (0 until total).map { doc.getPage(it) }
            val origIndex = IdentityHashMap<COSDictionary, Int>()
            allPages.forEachIndexed { i, p -> origIndex[p.cosObject] = i }
            val keepSet = keep.toHashSet()
            val newIndex = HashMap<Int, Int>()
            keep.forEachIndexed { n, o -> newIndex[o] = n }
            val named = Cos.namedDests(doc)
            val oldLabels = runCatching { doc.documentCatalog.pageLabels }.getOrNull()
            val labelStrings = runCatching { oldLabels?.labelsByPageIndices }.getOrNull()

            // Objekte, auf die der Teil nicht mehr verweisen darf
            val forbidden = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
            val oldTreeNodes = mutableListOf<COSDictionary>()
            collectPageTreeNodes(Cos.dict(cat.getItem(COSName.PAGES)), oldTreeNodes, Collections.newSetFromMap(IdentityHashMap()))
            forbidden.addAll(oldTreeNodes)
            val annotsOfRemoved = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
            for (i in 0 until total) if (i !in keepSet) {
                val pd = allPages[i].cosObject
                forbidden.add(pd)
                Cos.array(pd.getItem(COSName.ANNOTS))?.let { arr -> for (k in 0 until arr.size()) Cos.deref(arr.get(k))?.let { forbidden.add(it); annotsOfRemoved.add(it) } }
            }
            if (isCancelled()) throw java.util.concurrent.CancellationException()

            // 1) Seiten: geerbte Eigenschaften in die Seite übernehmen, neuer flacher Seitenbaum
            val keptPages = keep.map { allPages[it] }
            keptPages.forEach { forbidden.remove(it.cosObject) } // falls eine Seite doppelt im Seitenbaum steht
            for (p in keptPages) materialize(p.cosObject)
            val newRoot = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.PAGES)
                val kids = COSArray()
                keptPages.forEach { p -> kids.add(p.cosObject); p.cosObject.setItem(COSName.PARENT, this) }
                setItem(COSName.KIDS, kids)
                setInt(COSName.COUNT, keptPages.size)
            }
            cat.setItem(COSName.PAGES, newRoot)
            forbidden.remove(newRoot)

            // Ziele auflösen: liefert Originalseite oder -1
            fun resolve(value: COSBase?): COSArray? {
                val arr = Cos.destArray(value, named) ?: return null
                // Ziel als Seitennummer statt Seitenobjekt: auf das Seitenobjekt umstellen, sonst stimmt es im Teil nicht
                val first = Cos.deref(if (arr.size() > 0) arr.get(0) else null)
                if (first is COSNumber) {
                    val idx = first.intValue()
                    if (idx in keepSet) arr.set(0, allPages[idx].cosObject)
                }
                return arr
            }
            fun targetPage(value: COSBase?): Int = Cos.pageIndex(resolve(value), origIndex)

            // 2) Anmerkungen der behaltenen Seiten: Seitenbezug, Links, Aktionen
            val keptAnnots = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
            val keptWidgets = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
            for (p in keptPages) {
                val arr = Cos.array(p.cosObject.getItem(COSName.ANNOTS)) ?: continue
                for (k in 0 until arr.size()) {
                    val a = Cos.dict(arr.get(k)) ?: continue
                    keptAnnots += a
                    stats.annotations++
                    if (a.getCOSName(COSName.SUBTYPE)?.name == "Widget") keptWidgets += a
                    // /P muss auf die eigene Seite zeigen
                    if (a.containsKey(COSName.P)) a.setItem(COSName.P, p.cosObject)
                    fixActions(a, ::targetPage, ::resolve, keepSet, crossTarget, stats, isLink = a.getCOSName(COSName.SUBTYPE)?.name == "Link")
                }
            }
            for (p in keptPages) {
                val arr = Cos.array(p.cosObject.getItem(COSName.ANNOTS)) ?: continue
                for (k in 0 until arr.size()) {
                    val a = Cos.dict(arr.get(k)) ?: continue
                    // Antworten/Popups auf Anmerkungen anderer Seiten
                    Cos.dict(a.getItem(COSName.getPDFName("IRT")))?.let { if (it !in keptAnnots) a.removeItem(COSName.getPDFName("IRT")) }
                }
                Cos.dict(p.cosObject.getItem(COSName.AA))?.let { aa -> fixAdditionalActions(aa, ::targetPage, ::resolve, keepSet, crossTarget, stats) }
                p.cosObject.removeItem(COSName.getPDFName("B")) // Artikel-Perlen
            }

            // 3) Formular: nur Felder mit Widgets auf behaltenen Seiten
            val removedAnnots = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>()).apply {
                addAll(annotsOfRemoved); removeAll(keptAnnots)
            }
            // Dokument-Aktionen (/AA des Katalogs) mit Ziel auf entfernte Seiten
            Cos.dict(cat.getItem(COSName.AA))?.let { aa -> fixAdditionalActions(aa, ::targetPage, ::resolve, keepSet, crossTarget, stats) }
            Cos.dict(cat.getItem(COSName.ACRO_FORM))?.let { form ->
                // XFA-Formulare listen alle Originalfelder und hätten Vorrang vor /Fields → entfernen
                if (form.containsKey(COSName.getPDFName("XFA"))) {
                    form.removeItem(COSName.getPDFName("XFA"))
                    log("    XFA form data removed (it describes the whole original); the regular form fields remain")
                }
                cat.removeItem(COSName.getPDFName("NeedsRendering"))
                val fields = Cos.array(form.getItem(COSName.FIELDS))
                if (fields != null) {
                    val keptFields = COSArray()
                    val visited = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
                    for (i in 0 until fields.size()) {
                        val f = Cos.dict(fields.get(i)) ?: continue
                        if (pruneField(f, removedAnnots, visited)) keptFields.add(fields.get(i))
                    }
                    form.setItem(COSName.FIELDS, keptFields)
                    stats.formFields = keptWidgets.size
                    Cos.array(form.getItem(COSName.getPDFName("CO")))?.let { co ->
                        val keptCo = COSArray()
                        for (i in 0 until co.size()) Cos.dict(co.get(i))?.let { if (fieldAlive(it, removedAnnots, visited)) keptCo.add(co.get(i)) }
                        form.setItem(COSName.getPDFName("CO"), keptCo)
                    }
                }
            }

            // 4) Gliederung: nur Punkte mit Ziel im Teil; Unterpunkte ausgefallener Punkte rücken auf
            Cos.dict(cat.getItem(COSName.OUTLINES))?.let { outlines ->
                val kept = filterOutline(outlines, ::targetPage, keepSet, Collections.newSetFromMap(IdentityHashMap()), 0)
                relink(outlines, kept)
                stats.outlineItems = countOutline(kept)
                if (kept.isEmpty()) cat.removeItem(COSName.OUTLINES)
            }

            // 5) Benannte Ziele: nur solche im Teil
            Cos.dict(cat.getItem(COSName.DESTS))?.let { d ->
                for (k in d.keySet().toList()) if (targetPage(d.getItem(k)) !in keepSet) d.removeItem(k)
                stats.namedDests += d.size()
            }
            val names = Cos.dict(cat.getItem(COSName.NAMES))
            names?.let { n ->
                Cos.dict(n.getItem(COSName.DESTS))?.let { tree ->
                    val entries = Cos.nameTree(tree).filter { e -> targetPage(e.value) in keepSet }
                    n.setItem(COSName.DESTS, flatNameTree(entries))
                    stats.namedDests += entries.size
                }
            }

            // 6) Dokument-Anhänge: mit Seitenbezug („p. 8“, „S. 12“) nur in den Teil mit dieser Seite
            names?.let { n ->
                val ef = COSName.getPDFName("EmbeddedFiles")
                Cos.dict(n.getItem(ef))?.let { tree ->
                    val entries = Cos.nameTree(tree)
                    val keptEntries = entries.filter { e ->
                        val desc = Cos.dict(e.value)?.let { Cos.string(it.getItem(COSName.getPDFName("Desc"))) }.orEmpty()
                        val ref = Attachments.pageRef(desc, labelStrings, total)
                        when {
                            ref >= 0 -> ref in keepSet
                            options.attachmentsInEveryPart -> true
                            else -> firstPart // „nur in den ersten Teil“
                        }
                    }
                    n.setItem(ef, flatNameTree(keptEntries))
                    stats.attachments = keptEntries.size
                    if (keptEntries.size != entries.size) log("    Attachments: ${keptEntries.size} of ${entries.size} kept (page reference)")
                }
            }

            // 7) Startansicht auf entfernte Seite → entfernen
            cat.getItem(COSName.getPDFName("OpenAction"))?.let { oa ->
                val d = Cos.deref(oa)
                val tp = when (d) {
                    is COSArray -> targetPage(d)
                    is COSDictionary -> if (d.getCOSName(Cos.S) == Cos.GOTO) targetPage(d.getItem(Cos.D)) else -2
                    else -> -2
                }
                if (tp == -1 || (tp >= 0 && tp !in keepSet)) cat.removeItem(COSName.getPDFName("OpenAction"))
            }

            // 8) Strukturbaum und Artikel verweisen auf alle Seiten → entfernen (nicht teilbar)
            if (cat.containsKey(COSName.STRUCT_TREE_ROOT)) {
                cat.removeItem(COSName.STRUCT_TREE_ROOT)
                cat.removeItem(COSName.MARK_INFO)
                keptPages.forEach { it.cosObject.removeItem(COSName.STRUCT_PARENTS) }
                log("    Structure tree (tags) removed – it refers to all pages of the original")
            }
            cat.removeItem(COSName.getPDFName("Threads"))

            // 9) Seitenbezeichnungen
            rebuildPageLabels(doc, oldLabels, keep, total)

            // 10) Sicherheitsnetz: übrige Verweise auf entfernte Seiten/Anmerkungen kappen
            forbidden.removeAll(keptAnnots) // (falls eine Anmerkung auf mehreren Seiten hängt)
            val streams = mutableListOf<COSStream>()
            stats.danglingRemoved = sweep(cat, keptPages.map { it.cosObject }, forbidden, streams)
            if (stats.danglingRemoved > 0) log("    ${stats.danglingRemoved} further references to removed pages cut")

            // 11) Verlustfrei verkleinern
            if (options.stripAsciiEncoding) for (st in streams) {
                if (isCancelled()) throw java.util.concurrent.CancellationException()
                runCatching { stripAscii(st, stats) }.onFailure { log("    Stream left unchanged: ${it.message}") }
            }
            if (stats.reencoded > 0) log("    ${stats.reencoded} streams shrunk losslessly (−${stats.savedBytes / 1024} KB)")

            if (isCancelled()) throw java.util.concurrent.CancellationException()
            doc.save(out)
        }
        return stats
    }

    // ------------------------------------------------------------------ Seiten

    private fun collectPageTreeNodes(node: COSDictionary?, out: MutableList<COSDictionary>, seen: MutableSet<COSDictionary>) {
        if (node == null || !seen.add(node)) return
        if (node.getCOSName(COSName.TYPE) == COSName.PAGES || node.containsKey(COSName.KIDS)) {
            out += node
            Cos.array(node.getItem(COSName.KIDS))?.let { k -> for (i in 0 until k.size()) collectPageTreeNodes(Cos.dict(k.get(i)), out, seen) }
        }
    }

    /** Geerbte Seiteneigenschaften (Resources, MediaBox, CropBox, Rotate) direkt in die Seite schreiben. */
    private fun materialize(page: COSDictionary) {
        for (key in listOf(COSName.RESOURCES, COSName.MEDIA_BOX, COSName.CROP_BOX, COSName.ROTATE)) {
            if (page.containsKey(key)) continue
            var node = Cos.dict(page.getItem(COSName.PARENT))
            var guard = 0
            while (node != null && guard++ < 64) {
                val v = node.getItem(key)
                if (v != null) { page.setItem(key, v); break }
                node = Cos.dict(node.getItem(COSName.PARENT))
            }
        }
        if (!page.containsKey(COSName.RESOURCES)) page.setItem(COSName.RESOURCES, COSDictionary())
    }

    // ------------------------------------------------------------------ Links & Aktionen

    private fun fixActions(
        a: COSDictionary, targetPage: (COSBase?) -> Int, resolve: (COSBase?) -> COSArray?, keepSet: Set<Int>,
        crossTarget: (Int) -> Pair<String, Int>?, stats: PartStats, isLink: Boolean
    ) {
        // /Dest direkt
        a.getItem(Cos.DEST)?.let { d ->
            val tp = targetPage(d)
            if (tp >= 0 && tp !in keepSet) {
                a.removeItem(Cos.DEST)
                val x = crossTarget(tp)
                if (x != null) { a.setItem(Cos.A, goToR(x, resolve(d))); stats.linksToOtherParts++ }
                else stats.linksDeactivated++
            } else if (tp >= 0 && isLink) stats.linksInternal++
        }
        // /A (auch verkettete /Next-Aktionen)
        Cos.dict(a.getItem(Cos.A))?.let { act ->
            when (val r = fixAction(act, targetPage, resolve, keepSet, crossTarget, stats, isLink)) {
                null -> a.removeItem(Cos.A)
                act -> Unit
                else -> a.setItem(Cos.A, r)
            }
        }
        Cos.dict(a.getItem(COSName.AA))?.let { aa -> fixAdditionalActions(aa, targetPage, resolve, keepSet, crossTarget, stats) }
    }

    private fun fixAdditionalActions(
        aa: COSDictionary, targetPage: (COSBase?) -> Int, resolve: (COSBase?) -> COSArray?, keepSet: Set<Int>,
        crossTarget: (Int) -> Pair<String, Int>?, stats: PartStats
    ) {
        for (k in aa.keySet().toList()) {
            val act = Cos.dict(aa.getItem(k)) ?: continue
            when (val r = fixAction(act, targetPage, resolve, keepSet, crossTarget, stats, false)) {
                null -> aa.removeItem(k)
                act -> Unit
                else -> aa.setItem(k, r)
            }
        }
    }

    /** @return dieselbe Aktion, eine Ersatzaktion (GoToR) oder null (entfernen). */
    private fun fixAction(
        act: COSDictionary, targetPage: (COSBase?) -> Int, resolve: (COSBase?) -> COSArray?, keepSet: Set<Int>,
        crossTarget: (Int) -> Pair<String, Int>?, stats: PartStats, isLink: Boolean, depth: Int = 0
    ): COSDictionary? {
        if (depth > 10) return act
        Cos.dict(act.getItem(Cos.NEXT))?.let { nx ->
            val r = fixAction(nx, targetPage, resolve, keepSet, crossTarget, stats, false, depth + 1)
            if (r == null) act.removeItem(Cos.NEXT) else if (r !== nx) act.setItem(Cos.NEXT, r)
        }
        if (act.getCOSName(Cos.S) != Cos.GOTO) return act
        val tp = targetPage(act.getItem(Cos.D))
        if (tp < 0 || tp in keepSet) { if (tp >= 0 && isLink) stats.linksInternal++; return act }
        val x = crossTarget(tp)
        val next = Cos.dict(act.getItem(Cos.NEXT))
        return if (x != null) {
            if (isLink) stats.linksToOtherParts++
            goToR(x, resolve(act.getItem(Cos.D))).also { if (next != null) it.setItem(Cos.NEXT, next) }
        } else {
            if (isLink) stats.linksDeactivated++
            next // eine folgende Aktion bleibt erhalten
        }
    }

    /** Verweis in eine andere Teildatei desselben Ordners (Seite + Ansicht des ursprünglichen Ziels). */
    private fun goToR(target: Pair<String, Int>, orig: COSArray?): COSDictionary {
        val d = COSArray()
        d.add(COSInteger.get(target.second.toLong()))
        if (orig != null && orig.size() > 1) for (i in 1 until orig.size()) d.add(Cos.deref(orig.get(i)) ?: COSNull.NULL)
        else d.add(COSName.getPDFName("Fit"))
        return COSDictionary().apply {
            setItem(COSName.TYPE, COSName.getPDFName("Action"))
            setItem(Cos.S, COSName.getPDFName("GoToR"))
            setItem(COSName.F, COSDictionary().apply {
                setItem(COSName.TYPE, COSName.getPDFName("Filespec"))
                setItem(COSName.F, COSString(target.first))
                setItem(COSName.getPDFName("UF"), COSString(target.first))
            })
            setItem(Cos.D, d)
            setItem(COSName.getPDFName("NewWindow"), COSBoolean.FALSE)
        }
    }

    // ------------------------------------------------------------------ Formular

    /**
     * Felder kürzen: Widgets auf entfernten Seiten fallen weg (samt passender /Opt-Einträge bei Optionsfeldern).
     * Felder ohne Widget (versteckte Datenfelder) bleiben erhalten. Liefert false, wenn vom Feld nichts übrig bleibt.
     */
    private fun pruneField(f: COSDictionary, removed: Set<COSBase>, visited: MutableSet<COSDictionary>): Boolean {
        if (!visited.add(f)) return f !in removed
        if (f in removed) return false
        val kids = Cos.array(f.getItem(COSName.KIDS)) ?: return true
        val keptKids = COSArray()
        val keptIdx = mutableListOf<Int>()
        for (i in 0 until kids.size()) {
            val k = Cos.dict(kids.get(i)) ?: continue
            if (pruneField(k, removed, visited)) { keptKids.add(kids.get(i)); keptIdx += i }
        }
        if (keptKids.size() == 0) return false
        if (keptKids.size() != kids.size()) {
            // /Opt gehört bei Kontrollkästchen/Optionsfeldern Eintrag für Eintrag zu /Kids
            val opt = Cos.array(f.getItem(COSName.OPT))
            if (opt != null && opt.size() == kids.size() && f.getCOSName(COSName.FT)?.name == "Btn") {
                f.setItem(COSName.OPT, COSArray().apply { keptIdx.forEach { add(opt.get(it)) } })
            }
            f.setItem(COSName.KIDS, keptKids)
        }
        return true
    }

    private fun fieldAlive(f: COSDictionary, removed: Set<COSBase>, visited: Set<COSDictionary>): Boolean =
        f !in removed && (f in visited || !f.containsKey(COSName.KIDS) || (Cos.array(f.getItem(COSName.KIDS))?.size() ?: 0) > 0)

    // ------------------------------------------------------------------ Gliederung

    private fun filterOutline(
        parent: COSDictionary, targetPage: (COSBase?) -> Int, keepSet: Set<Int>,
        seen: MutableSet<COSDictionary>, depth: Int
    ): List<COSDictionary> {
        val result = mutableListOf<COSDictionary>()
        if (depth > 40) return result
        var item = Cos.dict(parent.getItem(Cos.FIRST))
        var guard = 0
        while (item != null && guard++ < 20_000 && seen.add(item)) {
            val next = Cos.dict(item.getItem(Cos.NEXT))
            val keptKids = filterOutline(item, targetPage, keepSet, seen, depth + 1)
            val tp = targetPage(Cos.targetOf(item))
            val hasPageTarget = tp >= 0
            when {
                hasPageTarget && tp in keepSet -> { relink(item, keptKids); result += item }
                hasPageTarget -> result += keptKids             // Ziel außerhalb: Unterpunkte rücken auf
                keptKids.isNotEmpty() -> { relink(item, keptKids); result += item } // reiner Ordner
                // Punkte mit anderer Aktion (Web-Link, Datei, JavaScript …) gelten für jeden Teil
                Cos.targetOf(item) == null && item.containsKey(Cos.A) -> { relink(item, emptyList()); result += item }
                else -> Unit
            }
            item = next
        }
        return result
    }

    /** Kinderliste eines Gliederungsknotens neu verketten (inkl. /Count mit erhaltenem Auf-/Zu-Zustand). */
    private fun relink(parent: COSDictionary, kids: List<COSDictionary>) {
        if (kids.isEmpty()) {
            parent.removeItem(Cos.FIRST); parent.removeItem(COSName.LAST); parent.removeItem(COSName.COUNT); return
        }
        kids.forEachIndexed { i, k ->
            k.setItem(COSName.PARENT, parent)
            if (i > 0) k.setItem(COSName.PREV, kids[i - 1]) else k.removeItem(COSName.PREV)
            if (i < kids.size - 1) k.setItem(Cos.NEXT, kids[i + 1]) else k.removeItem(Cos.NEXT)
        }
        parent.setItem(Cos.FIRST, kids.first())
        parent.setItem(COSName.LAST, kids.last())
        val visible = kids.sumOf { 1 + visibleBelow(it) }
        val isRoot = parent.getCOSName(COSName.TYPE)?.name == "Outlines" || !parent.containsKey(COSName.TITLE)
        val wasOpen = isRoot || ((Cos.deref(parent.getItem(COSName.COUNT)) as? COSNumber)?.intValue() ?: 0) > 0
        parent.setInt(COSName.COUNT, if (wasOpen) visible else -visible)
    }

    private fun visibleBelow(item: COSDictionary): Int {
        val c = (Cos.deref(item.getItem(COSName.COUNT)) as? COSNumber)?.intValue() ?: 0
        return if (c > 0) c else 0
    }

    private fun countOutline(items: List<COSDictionary>, depth: Int = 0): Int {
        if (depth > 40) return 0
        var n = 0
        for (it in items) {
            n++
            var c = Cos.dict(it.getItem(Cos.FIRST)); val kids = mutableListOf<COSDictionary>(); var g = 0
            while (c != null && g++ < 20_000) { kids += c; c = Cos.dict(c.getItem(Cos.NEXT)) }
            n += countOutline(kids, depth + 1)
        }
        return n
    }

    // ------------------------------------------------------------------ Namensbäume, Seitenbezeichnungen

    /** Namensbaum als ein Blatt; Schlüssel als Original-Objekte, sortiert nach Bytes (wie die PDF-Norm verlangt). */
    private fun flatNameTree(entries: List<Cos.NameEntry>): COSDictionary {
        fun bytes(k: COSBase): ByteArray = when (k) { is COSString -> k.bytes; is COSName -> k.name.toByteArray(Charsets.UTF_8); else -> ByteArray(0) }
        val cmp = Comparator<ByteArray> { a, b ->
            for (i in 0 until minOf(a.size, b.size)) { val d = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF); if (d != 0) return@Comparator d }
            a.size - b.size
        }
        val arr = COSArray()
        entries.sortedWith(Comparator { x, y -> cmp.compare(bytes(x.key), bytes(y.key)) }).forEach { e -> arr.add(e.key); arr.add(e.value) }
        return COSDictionary().apply { setItem(Cos.NAMES, arr) }
    }

    /** Seitenbezeichnungen so übernehmen, dass jede Seite ihre ursprüngliche (gedruckte) Seitenzahl behält. */
    private fun rebuildPageLabels(doc: PDDocument, old: PDPageLabels?, keep: IntArray, total: Int) {
        val cat = doc.documentCatalog
        if (old == null && !options.keepPageNumbers) return
        data class R(val start: Int, val style: String?, val prefix: String?, val first: Int)
        val ranges: List<R> = if (old != null) {
            old.pageIndices.sorted().mapNotNull { s -> old.getPageLabelRange(s)?.let { R(s, it.style, it.prefix, it.start.coerceAtLeast(1)) } }
        } else listOf(R(0, PDPageLabelRange.STYLE_DECIMAL, null, 1))
        if (ranges.isEmpty()) return
        // Ohne vorhandene Bezeichnungen und ohne Lücken ab Seite 1 ist nichts zu tun
        if (old == null && keep.firstOrNull() == 0 && keep.last() == keep.size - 1) {
            return
        }
        val labels = PDPageLabels(doc)
        var prevRange: R? = null
        var prevOrig = -2
        keep.forEachIndexed { n, o ->
            val r = ranges.lastOrNull { it.start <= o } ?: ranges.first()
            if (n == 0 || r != prevRange || o != prevOrig + 1) {
                val item = PDPageLabelRange()
                r.style?.let { item.style = it }
                r.prefix?.let { item.prefix = it }
                item.start = r.first + (o - r.start).coerceAtLeast(0)
                labels.setLabelItem(n, item)
            }
            prevRange = r; prevOrig = o
        }
        cat.pageLabels = labels
    }

    // ------------------------------------------------------------------ Sicherheitsnetz

    /**
     * Durchläuft alle vom Katalog und den behaltenen Seiten erreichbaren Objekte und entfernt Verweise auf
     * [forbidden] (entfernte Seiten, ihre Anmerkungen, alte Seitenbaumknoten). Liefert die Zahl der gekappten Verweise.
     */
    private fun sweep(cat: COSDictionary, pages: List<COSDictionary>, forbidden: Set<COSBase>, streams: MutableList<COSStream>): Int {
        val seen = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
        var cut = 0
        val stack = ArrayDeque<COSBase>()
        fun bad(v: COSBase?): Boolean = v != null && Cos.deref(v).let { it != null && it in forbidden }
        // Katalog ohne /Pages (die neue Wurzel wird gezielt behandelt)
        for (k in cat.keySet().toList()) {
            if (k == COSName.PAGES) continue
            val v = cat.getItem(k)
            if (bad(v)) { cat.removeItem(k); cut++ } else v?.let { stack.add(it) }
        }
        for (p in pages) {
            seen.add(p)
            for (k in p.keySet().toList()) {
                if (k == COSName.PARENT) continue
                val v = p.getItem(k)
                if (bad(v)) { p.removeItem(k); cut++ } else v?.let { stack.add(it) }
            }
        }
        val pageSet = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>()).apply { addAll(pages) }
        while (stack.isNotEmpty()) {
            val raw = stack.removeLast()
            val obj = Cos.deref(raw) ?: continue
            if (!seen.add(obj)) continue
            if (obj is COSStream) streams += obj
            when (obj) {
                is COSDictionary -> { // auch COSStream
                    for (k in obj.keySet().toList()) {
                        val v = obj.getItem(k)
                        if (bad(v)) { obj.removeItem(k); cut++; continue }
                        // /Parent einer behaltenen Seite zeigt auf die neue Wurzel – nicht weiter verfolgen
                        if (k == COSName.PARENT && Cos.deref(v) in pageSet) continue
                        v?.let { stack.add(it) }
                    }
                }
                is COSArray -> {
                    for (i in 0 until obj.size()) {
                        val v = obj.get(i)
                        if (bad(v)) { obj.set(i, COSNull.NULL); cut++ } else v?.let { stack.add(it) }
                    }
                }
                else -> Unit
            }
        }
        return cut
    }

    // ------------------------------------------------------------------ Verlustfreies Verkleinern

    /**
     * Entfernt eine vorgeschaltete ASCII85-/ASCIIHex-Kodierung (z. B. [/ASCII85Decode /FlateDecode]).
     * Die eigentlichen Daten (Bildpunkte, Seiteninhalt) bleiben Byte für Byte gleich – nur die Textverpackung,
     * die ca. 25 % (ASCII85) bzw. 100 % (ASCIIHex) Platz kostet, entfällt.
     */
    private fun stripAscii(st: COSStream, stats: PartStats) {
        val filters = Cos.deref(st.getItem(COSName.FILTER))
        val list: List<COSName> = when (filters) {
            is COSName -> listOf(filters)
            is COSArray -> (0 until filters.size()).mapNotNull { Cos.deref(filters.get(it)) as? COSName }
            else -> return
        }
        if (list.isEmpty()) return
        val first = list[0]
        if (first != COSName.ASCII85_DECODE && first != COSName.ASCII85_DECODE_ABBREVIATION &&
            first != COSName.ASCII_HEX_DECODE && first != COSName.ASCII_HEX_DECODE_ABBREVIATION) return
        val rawLen = (Cos.deref(st.getItem(COSName.LENGTH)) as? COSNumber)?.longValue() ?: 0L
        if (rawLen <= 0 || rawLen > 8L * 1024 * 1024) return // größere Ströme unverändert (Arbeitsspeicher)
        // Fehlerhafte Kombination: mehrere Filter, aber nur ein Parameter-Wörterbuch → unangetastet lassen
        if (list.size > 1 && Cos.deref(st.getItem(COSName.DECODE_PARMS)) is COSDictionary) return
        val raw = st.createRawInputStream().use { it.readBytes() }
        val decoded = java.io.ByteArrayOutputStream(raw.size)
        com.tom_roush.pdfbox.filter.FilterFactory.INSTANCE.getFilter(first)
            .decode(java.io.ByteArrayInputStream(raw), decoded, st, 0)
        val bytes = decoded.toByteArray()
        if (bytes.size >= raw.size) return
        st.createRawOutputStream().use { it.write(bytes) }
        val rest = list.drop(1)
        when (rest.size) {
            0 -> st.removeItem(COSName.FILTER)
            1 -> st.setItem(COSName.FILTER, rest[0])
            else -> st.setItem(COSName.FILTER, COSArray().apply { rest.forEach { add(it) } })
        }
        // Decodier-Parameter: erster Eintrag gehört zur entfernten Stufe
        for (key in listOf(COSName.DECODE_PARMS, COSName.DP)) {
            val dp = Cos.deref(st.getItem(key))
            if (dp is COSArray) {
                val restDp = COSArray().apply { for (i in 1 until dp.size()) add(dp.get(i)) }
                when {
                    rest.isEmpty() || restDp.size() == 0 -> st.removeItem(key)
                    rest.size == 1 -> st.setItem(key, restDp.get(0))
                    else -> st.setItem(key, restDp)
                }
            } else if (dp != null && list.size == 1) st.removeItem(key)
        }
        stats.reencoded++
        stats.savedBytes += raw.size - bytes.size
    }
}
