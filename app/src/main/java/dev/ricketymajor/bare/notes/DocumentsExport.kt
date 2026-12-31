package dev.ricketymajor.bare.notes

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore

/** Writes Documents/Bare/[name] through MediaStore: no storage permission (ADR-007). `notas.md` (M1), `ajustes.json` (F3). */
class DocumentsExport(private val resolver: ContentResolver, private val name: String, private val mime: String) {
    private val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Replaces the whole file with [text]. False on any MediaStore failure (the data stays in the app). */
    fun write(text: String): Boolean = try {
        val uri = find() ?: create()
        uri != null && resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (e: Exception) { // IOException, SecurityException, IllegalArgumentException/StateException from MediaStore
        false
    }

    /** Only files this app created are visible without permissions, which is exactly ours. */
    private fun find(): Uri? = resolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
        arrayOf(DIR, name),
        null,
    )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null }

    private fun create(): Uri? = resolver.insert(
        collection,
        ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, DIR)
        },
    )

    private companion object {
        const val DIR = "Documents/Bare/"
    }
}
