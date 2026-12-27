/*
 * Storage Access Framework output: the folder the user picked with Android's own folder picker.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class SafFolder(resolver: ContentResolver, tree: Uri) : SafParent(resolver, Saf.folderDocument(tree))

class SafDir(resolver: ContentResolver, private val uri: Uri, override val name: String) : SafParent(resolver, uri), OutputDir {
    override val key: String get() = uri.toString()
    override fun delete(): Boolean = DocumentsContract.deleteDocument(resolver, uri)
}

open class SafParent(protected val resolver: ContentResolver, private val parent: Uri) : OutputFolder {
    override fun createDir(name: String): OutputDir {
        val uri = DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: throw IOException("createDocument returned nothing")
        return SafDir(resolver, uri, Saf.displayName(resolver, uri) ?: name)
    }

    override fun create(name: String): OutputDoc {
        // octet-stream so the provider keeps our extension instead of appending its own.
        val uri = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
            ?: throw IOException("createDocument returned nothing")
        return SafDoc(resolver, uri, Saf.displayName(resolver, uri) ?: name)
    }
}

class SafDoc(private val resolver: ContentResolver, private val uri: Uri, override val name: String) : OutputDoc {
    override val key: String get() = uri.toString()
    override fun openOutput(): OutputStream = resolver.openOutputStream(uri, "w") ?: throw IOException("cannot open for writing")
    override fun openInput(): InputStream = resolver.openInputStream(uri) ?: throw IOException("cannot open for reading")
    override fun delete(): Boolean = DocumentsContract.deleteDocument(resolver, uri)
}

/** The patches folder and what is in it (1.5.0). */
class SafNode private constructor(private val resolver: ContentResolver, val uri: Uri, override val name: String,
                                  override val isDir: Boolean, override val size: Long, override val modified: Long) : PatchNode {
    override val id: String get() = uri.toString()

    override fun children(): List<PatchNode> {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        val out = mutableListOf<PatchNode>()
        val list = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
        val cursor = try {
            resolver.query(list, columns, null, null, null)
        } catch (e: RuntimeException) { // how a storage says the folder is gone, or access to it
            throw IOException("cannot read the folder $name", e)
        } ?: throw IOException("cannot read the folder $name")
        cursor.use { c ->
            while (c.moveToNext()) {
                out += SafNode(resolver, DocumentsContract.buildDocumentUriUsingTree(uri, c.getString(0) ?: continue), c.getString(1) ?: continue,
                    c.getString(2) == Document.MIME_TYPE_DIR, if (c.isNull(3)) -1 else c.getLong(3), if (c.isNull(4)) 0 else c.getLong(4))
            }
        }
        return out
    }

    override fun openInput(): InputStream = resolver.openInputStream(uri) ?: throw IOException("cannot open $name for reading")
    override fun openOutput(): OutputStream = resolver.openOutputStream(uri, "w") ?: throw IOException("cannot open $name for writing")

    override fun createDir(name: String) = create(name, Document.MIME_TYPE_DIR)
    override fun createFile(name: String) = create(name, "application/octet-stream")

    private fun create(name: String, type: String): PatchNode {
        val made = change("create $name") { DocumentsContract.createDocument(resolver, uri, type, name) } ?: throw IOException("cannot create $name")
        return SafNode(resolver, made, Saf.displayName(resolver, made) ?: name, type == Document.MIME_TYPE_DIR, -1, 0)
    }

    override fun rename(name: String): PatchNode {
        // Null means it kept its identity.
        val made = change("rename ${this.name}") { DocumentsContract.renameDocument(resolver, uri, name) } ?: uri
        return SafNode(resolver, made, Saf.displayName(resolver, made) ?: name, isDir, size, modified)
    }

    override fun delete() {
        if (!change("delete $name") { DocumentsContract.deleteDocument(resolver, uri) }) throw IOException("cannot delete $name")
    }

    private fun <T> change(what: String, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        throw IOException("cannot $what", e)
    }

    companion object {
        fun root(resolver: ContentResolver, tree: Uri) = SafNode(resolver, Saf.folderDocument(tree), "patches folder", true, -1, 0)
    }
}

object Saf {
    /** The folder's own document. A chosen folder is a tree the user picked, or a folder in such a tree (UPRZX/Roms, 1.5.0). */
    fun folderDocument(folder: Uri): Uri = if (inTree(folder)) folder
        else DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    private fun inTree(folder: Uri) = folder.pathSegments.let { it.size >= 4 && it[0] == "tree" && it[2] == "document" }

    /** The tree the user gave access to, which is what Android remembers. */
    fun grant(folder: Uri): Uri = DocumentsContract.buildTreeDocumentUri(folder.authority, DocumentsContract.getTreeDocumentId(folder))

    fun same(a: Uri?, b: Uri?) = a != null && b != null && a.authority == b.authority &&
        DocumentsContract.getDocumentId(folderDocument(a)) == DocumentsContract.getDocumentId(folderDocument(b))

    /** Its name as shown, or null if it is gone. */
    fun folderName(resolver: ContentResolver, folder: Uri): String? =
        displayName(resolver, folderDocument(folder))?.let { if (inTree(folder)) "$DEFAULT_HOME/$it" else it }

    fun displayName(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}
