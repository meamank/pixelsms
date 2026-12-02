package com.meamank.pixelsms.data.mms

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/** Exposes only random, per-transfer PDU files through explicit temporary URI grants. */
class MmsTransferProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri): String { resolve(uri); return MmsPush.MIME_TYPE }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = resolve(uri)
        val flags = when (mode) {
            "r" -> ParcelFileDescriptor.MODE_READ_ONLY
            "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            else -> throw FileNotFoundException("Unsupported MMS transfer mode")
        }
        return ParcelFileDescriptor.open(file, flags)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val file = resolve(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        require(columns.all { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE })
        return MatrixCursor(columns).apply {
            addRow(columns.map { if (it == OpenableColumns.SIZE) file.length() else "message.pdu" })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    private fun resolve(uri: Uri): File {
        val context = requireNotNull(context)
        if (uri.scheme != "content" || uri.authority != authority(context) || uri.query != null ||
            uri.fragment != null || uri.pathSegments.size != 2 || uri.pathSegments[0] != "transfer"
        ) throw FileNotFoundException("Invalid MMS transfer URI")
        return transferFile(context, uri.pathSegments[1]).also {
            if (!it.isFile) throw FileNotFoundException("Unknown MMS transfer")
        }
    }

    internal companion object {
        fun authority(context: Context) = "${context.packageName}.mms-transfer"
        fun transferFile(context: Context, token: String): File {
            require(runCatching { UUID.fromString(token).toString() == token }.getOrDefault(false))
            return File(File(context.noBackupFilesDir, "mms_transfers"), "$token.pdu")
        }
        fun uri(context: Context, token: String): Uri = Uri.Builder().scheme("content")
            .authority(authority(context)).appendPath("transfer").appendPath(token).build()
    }
}
