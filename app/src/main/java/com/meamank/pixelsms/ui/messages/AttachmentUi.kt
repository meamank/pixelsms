package com.meamank.pixelsms.ui.messages

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.meamank.pixelsms.data.messages.DraftAttachment
import com.meamank.pixelsms.data.messages.MAX_MESSAGE_ATTACHMENTS
import com.meamank.pixelsms.data.messages.OutgoingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A document selected for the next message, before its bytes are read. */
data class SelectedAttachment(
    val uri: Uri,
    val mimeType: String,
    val name: String?,
)

fun SelectedAttachment.toOutgoing() = OutgoingAttachment(uri, mimeType, name)

fun SelectedAttachment.toDraft() = DraftAttachment(uri.toString(), mimeType, name)

fun DraftAttachment.toSelected() = SelectedAttachment(Uri.parse(uri), mimeType, name)

val SelectedAttachmentListSaver = listSaver<List<SelectedAttachment>, String>(
    save = { list -> list.flatMap { listOf(it.uri.toString(), it.mimeType, it.name.orEmpty()) } },
    restore = { saved ->
        saved.chunked(3).mapNotNull { values ->
            if (values.size != 3) null
            else SelectedAttachment(
                uri = Uri.parse(values[0]),
                mimeType = values[1],
                name = values[2].ifEmpty { null },
            )
        }
    },
)

/** Launches the photo picker or the document picker, depending on user choice. */
class AttachmentPicker internal constructor(
    private val openPhotos: () -> Unit,
    private val openFiles: () -> Unit,
) {
    fun photos() = openPhotos()
    fun files() = openFiles()
}

@Composable
fun rememberAttachmentPicker(onPicked: (List<SelectedAttachment>) -> Unit): AttachmentPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnPicked by rememberUpdatedState(onPicked)

    fun resolve(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                uris.take(MAX_MESSAGE_ATTACHMENTS).mapNotNull { resolveSelected(context, it) }
            }
            if (resolved.isNotEmpty()) latestOnPicked(resolved)
        }
    }

    val photos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_MESSAGE_ATTACHMENTS),
    ) { uris -> resolve(uris) }
    val files = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> resolve(uris) }

    return remember(photos, files) {
        AttachmentPicker(
            openPhotos = {
                photos.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                )
            },
            openFiles = { files.launch(arrayOf("*/*")) },
        )
    }
}

@Composable
fun AttachmentInput(
    picker: AttachmentPicker,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(Icons.Outlined.AttachFile, contentDescription = "Attach a file")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Photos") },
                onClick = { expanded = false; picker.photos() },
            )
            DropdownMenuItem(
                text = { Text("Files") },
                onClick = { expanded = false; picker.files() },
            )
        }
    }
}

@Composable
fun AttachmentStrip(
    attachments: List<SelectedAttachment>,
    onRemove: (SelectedAttachment) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (attachments.isEmpty()) return
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(attachments, key = { it.uri.toString() }) { attachment ->
            InputChip(
                selected = false,
                onClick = {},
                enabled = enabled,
                label = {
                    Text(
                        attachment.name ?: attachment.mimeType.substringAfter('/').uppercase(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                avatar = {
                    if (attachment.mimeType.startsWith("image/")) {
                        AsyncImage(
                            model = attachment.uri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(24.dp).clip(CircleShape),
                        )
                    }
                },
                trailingIcon = {
                    IconButton(onClick = { onRemove(attachment) }, enabled = enabled) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove attachment")
                    }
                },
            )
        }
    }
}

private fun resolveSelected(context: Context, uri: Uri): SelectedAttachment? =
    runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.takeIf(String::isNotBlank) ?: "application/octet-stream"
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf(String::isNotBlank) else null
            }
            ?: uri.lastPathSegment
        // Document providers can keep the grant alive for a draft across restarts.
        // Photo-picker URIs may not support this; the failure is harmless.
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        SelectedAttachment(uri, mime, name)
    }.getOrNull()
