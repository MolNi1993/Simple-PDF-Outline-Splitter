package io.github.outlinesplitter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

enum class InputOrigin { SINGLE, MULTI, FOLDER }

/** Eine ausgewählte Eingabedatei. [folderTree] ist gesetzt, wenn sie über „Ordner“ gewählt wurde. */
data class InputPdf(
    val uri: Uri,
    val name: String,
    val size: Long,
    val origin: InputOrigin,
    val folderTree: Uri? = null,
    val folderLabel: String? = null
) {
    val key: String get() = uri.toString()
}

object Storage {
    private const val EXT_AUTH = "com.android.externalstorage.documents"
    private const val DL_AUTH = "com.android.providers.downloads.documents"
    private const val MEDIA_AUTH = "com.android.providers.media.documents"

    // ---------- Eingaben ----------

    fun describe(context: Context, uri: Uri, origin: InputOrigin): InputPdf {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (ni >= 0) name = c.getString(ni)
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                    }
                }
        }.onFailure { DebugLog.w("Metadata not readable: $uri", it) }
        return InputPdf(uri, name ?: uri.lastPathSegment ?: "PDF", size, origin)
    }

    fun takeRead(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure { DebugLog.w("Read access not persistable: $uri (${it.message})") }
    }

    fun takeReadWrite(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure { DebugLog.w("Write access not persistable: $uri (${it.message})") }
    }

    fun release(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun hasPersistedWrite(context: Context, tree: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    /** Alle PDFs (oberste Ebene) eines per Ordnerauswahl freigegebenen Ordners. */
    fun listPdfsInTree(context: Context, tree: Uri): List<InputPdf> {
        val label = treeLabel(context, tree)
        val treeDocId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeDocId)
        val out = mutableListOf<InputPdf>()
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            ), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (mime != "application/pdf" && !name.endsWith(".pdf", ignoreCase = true)) continue
                val size = if (c.isNull(3)) -1L else c.getLong(3)
                out += InputPdf(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                    name = name, size = size, origin = InputOrigin.FOLDER,
                    folderTree = tree, folderLabel = label
                )
            }
        }
        return out.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** Lesbare Pfadangabe für einen Ordner aus der Ordnerauswahl. */
    fun treeLabel(context: Context, tree: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
        if (tree.authority == EXT_AUTH && docId != null) {
            val type = docId.substringBefore(':')
            val rel = docId.substringAfter(':', "")
            val root = if (type.equals("primary", true)) Txt.get(R.string.storage_internal) else Txt.get(R.string.storage_sd)
            return if (rel.isEmpty()) root else "$root/$rel"
        }
        return DocumentFile.fromTreeUri(context, tree)?.name ?: docId ?: tree.toString()
    }

    // ---------- Zugriff auf Dateisystem (für „Ausgabe in den Eingabeordner“) ----------

    /** Nur für Tests: erzwingt das Ergebnis von [hasFileWriteAccess]. */
    @androidx.annotation.VisibleForTesting
    var fileAccessOverride: Boolean? = null

    fun hasFileWriteAccess(context: Context): Boolean = fileAccessOverride ?: runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** Versucht, den echten Dateipfad einer per Dateiauswahl gewählten Datei zu ermitteln. */
    fun resolveFile(context: Context, uri: Uri, knownName: String? = null, knownSize: Long = -1): File? {
        if (uri.scheme == "file") return uri.path?.let(::File)
        val candidates = mutableListOf<File>()
        runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                val docId = DocumentsContract.getDocumentId(uri)
                when (uri.authority) {
                    EXT_AUTH -> {
                        val type = docId.substringBefore(':')
                        val rel = docId.substringAfter(':', "")
                        val base = when {
                            type.equals("primary", true) -> Environment.getExternalStorageDirectory()
                            type.equals("home", true) -> File(Environment.getExternalStorageDirectory(), "Documents")
                            else -> File("/storage/$type")
                        }
                        candidates += File(base, rel)
                    }
                    DL_AUTH -> when {
                        docId.startsWith("raw:") -> candidates += File(docId.removePrefix("raw:"))
                        docId.startsWith("msf:") ->
                            queryData(context, MediaStore.Files.getContentUri("external"), docId.removePrefix("msf:"))
                                ?.let { candidates += File(it) }
                        docId.toLongOrNull() != null -> listOf(
                            "content://downloads/public_downloads",
                            "content://downloads/my_downloads",
                            "content://downloads/all_downloads"
                        ).forEach { base ->
                            queryData(context, Uri.parse(base), docId)?.let { candidates += File(it) }
                        }
                    }
                    MEDIA_AUTH -> {
                        val type = docId.substringBefore(':')
                        val id = docId.substringAfter(':')
                        val base = when (type) {
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> MediaStore.Files.getContentUri("external")
                        }
                        queryData(context, base, id)?.let { candidates += File(it) }
                    }
                }
            }
        }
        runCatching {
            context.contentResolver.query(uri, arrayOf("_data"), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) candidates += File(c.getString(0))
            }
        }
        candidates.firstOrNull { f -> f.isFile && (knownSize <= 0 || f.length() == knownSize) }?.let { return it }
        candidates.firstOrNull { it.isFile }?.let { return it }
        // Heuristik (nur bei exakt gleicher Größe): gleichnamige Datei im Download-Ordner
        if (knownName != null && knownSize > 0) {
            val dl = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), knownName)
            if (dl.isFile && dl.length() == knownSize) return dl
        }
        return null
    }

    private fun queryData(context: Context, base: Uri, id: String): String? = runCatching {
        context.contentResolver.query(base, arrayOf("_data"), "_id=?", arrayOf(id), null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }.getOrNull()

    fun prettyPath(f: File): String {
        val root = Environment.getExternalStorageDirectory().absolutePath
        return if (f.absolutePath.startsWith(root)) Txt.get(R.string.storage_internal) + f.absolutePath.removePrefix(root)
        else f.absolutePath
    }
}

// ---------- Ausgabeziele ----------

/** Ein vorbereiteter Ausgabeordner, in den die Teildateien geschrieben werden. */
interface OutputDir {
    val location: String
    /**
     * Reserviert die Dateinamen eines Laufs vorab (bei Namensgleichheit „ (2)“ usw.), damit Links zwischen den
     * Teilen die endgültigen Namen kennen. Vorhandene Dateien werden nie überschrieben.
     */
    fun reserve(fileNames: List<String>): List<String>
    /** Öffnet eine zuvor reservierte Datei. */
    fun create(reservedName: String): OutputStream
    /** Entfernt eine unvollständig geschriebene Datei wieder. */
    fun delete(actualName: String) {}
    fun finish() {}
}

sealed class OutputTarget {
    abstract fun prepare(context: Context, subfolder: String?): OutputDir

    /** Ordner, der über die Ordnerauswahl (SAF) freigegeben wurde. */
    class Saf(private val tree: Uri) : OutputTarget() {
        override fun prepare(context: Context, subfolder: String?): OutputDir {
            val root = DocumentFile.fromTreeUri(context, tree)
                ?: throw IOException(Txt.get(R.string.err_out_inaccessible))
            if (!root.canWrite()) throw IOException(Txt.get(R.string.err_no_write_out, root.name ?: ""))
            val dir = if (subfolder == null) root else
                root.findFile(subfolder)?.takeIf { it.isDirectory }
                    ?: root.createDirectory(subfolder)
                    ?: throw IOException(Txt.get(R.string.err_subfolder, subfolder))
            val existing = dir.listFiles().mapNotNull { it.name?.lowercase() }.toMutableSet()
            val label = Storage.treeLabel(context, tree) + (subfolder?.let { "/$it" } ?: "")
            val created = mutableMapOf<String, DocumentFile>()
            return object : OutputDir {
                override val location = label
                override fun delete(actualName: String) {
                    runCatching { created.remove(actualName)?.delete() }
                }
                override fun reserve(fileNames: List<String>): List<String> = fileNames.map { f ->
                    uniqueName(f) { it.lowercase() in existing }.also { existing += it.lowercase() }
                }
                override fun create(reservedName: String): OutputStream {
                    val doc = dir.createFile("application/pdf", reservedName)
                        ?: throw IOException(Txt.get(R.string.err_create_file, reservedName))
                    created[reservedName] = doc
                    if (doc.name != null && doc.name != reservedName)
                        DebugLog.w("   Storage created \"$reservedName\" as \"${doc.name}\"")
                    return context.contentResolver.openOutputStream(doc.uri, "w")
                        ?: throw IOException(Txt.get(R.string.err_write_file, reservedName))
                }
            }
        }
    }

    /** Normaler Dateipfad (Eingabeordner bei Einzel-/Mehrfachauswahl, braucht Dateizugriff). */
    class Directory(private val dir: File) : OutputTarget() {
        override fun prepare(context: Context, subfolder: String?): OutputDir {
            val target = if (subfolder == null) dir else File(dir, subfolder)
            if (!target.isDirectory && !target.mkdirs()) throw IOException(Txt.get(R.string.err_mkdir, target.path))
            if (!target.canWrite()) throw IOException(Txt.get(R.string.err_no_write_in, Storage.prettyPath(target)))
            val existing = (target.list() ?: emptyArray()).map { it.lowercase() }.toMutableSet()
            val written = mutableListOf<String>()
            return object : OutputDir {
                override val location = Storage.prettyPath(target)
                override fun reserve(fileNames: List<String>): List<String> = fileNames.map { f ->
                    // Zusätzlich direkt am Dateisystem prüfen (Unicode-Namen, parallel angelegte Dateien)
                    uniqueName(f) { it.lowercase() in existing || File(target, it).exists() }.also { existing += it.lowercase() }
                }
                override fun create(reservedName: String): OutputStream {
                    val f = File(target, reservedName)
                    written += f.absolutePath
                    return FileOutputStream(f)
                }
                override fun delete(actualName: String) {
                    val f = File(target, actualName)
                    if (f.delete()) written.remove(f.absolutePath)
                }
                override fun finish() {
                    if (written.isNotEmpty()) {
                        // Damit die Dateien sofort in Dateimanager/PC-Verbindung sichtbar sind
                        MediaScannerConnection.scanFile(context, written.toTypedArray(), null, null)
                    }
                }
            }
        }
    }
}

/** Hängt bei Namensgleichheit „ (2)“, „ (3)“ … an – vorhandene Dateien werden nie überschrieben. */
fun uniqueName(fileName: String, taken: (String) -> Boolean): String {
    if (!taken(fileName)) return fileName
    val base = fileName.substringBeforeLast('.', fileName)
    val ext = fileName.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    var n = 2
    while (taken("$base ($n)$ext")) n++
    return "$base ($n)$ext"
}
