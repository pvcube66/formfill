package com.vishy.formfill

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore

/**
 * Puts a fresh copy of the resume in Downloads, so it is first in the file picker's recent list.
 * Only copies this app made are replaced.
 */
fun publishResume(context: Context, store: Store): Boolean {
    if (Build.VERSION.SDK_INT < 29 || !store.resume.exists()) return false
    val files = MediaStore.Downloads.EXTERNAL_CONTENT_URI
    val resolver = context.contentResolver
    resolver.delete(files, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(store.resumeName))
    val uri = resolver.insert(files, ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, store.resumeName)
        put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
        // Its own folder, so an older file of yours with the same name does not force a rename.
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/FormFill")
    }) ?: return false
    resolver.openOutputStream(uri)?.use { out -> store.resume.inputStream().use { it.copyTo(out) } } ?: return false
    return true
}

/** Copies the newest PDF in your resume folder into the app. False if there is none to read. */
fun refreshResume(context: Context, store: Store): Boolean = runCatching {
    val tree = Uri.parse(store.resumeSource)
    val folder = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED)
    var newest: Triple<String, String, Long>? = null
    context.contentResolver.query(folder, columns, null, null, null)!!.use {
        while (it.moveToNext()) {
            val name = it.getString(1)
            if (name.endsWith(".pdf", ignoreCase = true) && it.getLong(2) >= (newest?.third ?: 0))
                newest = Triple(it.getString(0), name, it.getLong(2))
        }
    }
    val (id, name) = newest!!
    val bytes = context.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))!!.use { it.readBytes() }
    check(bytes.isNotEmpty())
    store.resume.writeBytes(bytes)
    store.resumeName = name
}.isSuccess
