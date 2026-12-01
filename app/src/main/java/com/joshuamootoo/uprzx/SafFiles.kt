/*
 * Storage Access Framework output: the folder the user picked with Android's own folder picker.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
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

object Saf {
    fun folderDocument(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    fun displayName(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}
