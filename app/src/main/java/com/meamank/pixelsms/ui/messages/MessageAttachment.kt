package com.meamank.pixelsms.ui.messages

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.messages.MessagePart
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MessageAttachment(part: MessagePart) {
    val context = LocalContext.current
    if (part.mimeType.startsWith("image/")) {
        val image by produceState<Bitmap?>(null, part.uri) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    check(SmsAccessChecker(context).checkAccess().canReadMessages)
                    require(part.uri.scheme == "content" && part.uri.authority == "mms" &&
                        part.uri.pathSegments.size == 2 && part.uri.pathSegments[0] == "part" &&
                        part.uri.lastPathSegment?.toLongOrNull() != null)
                    val resolver = context.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(part.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0)
                    var sample = 1
                    while (bounds.outWidth / sample > 768 || bounds.outHeight / sample > 768) sample *= 2
                    resolver.openInputStream(part.uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                }.getOrNull()
            }
        }
        if (image != null) {
            Image(remember(image) { requireNotNull(image).asImageBitmap() },
                contentDescription = stringResource(R.string.messages_image), contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 260.dp).heightIn(max = 240.dp))
        } else Text(stringResource(R.string.messages_image_placeholder), style = MaterialTheme.typography.bodySmall)
    } else {
        Text(stringResource(when {
            part.mimeType.startsWith("video/") -> R.string.messages_video
            part.mimeType.startsWith("audio/") -> R.string.messages_audio
            else -> R.string.messages_attachment
        }), style = MaterialTheme.typography.labelMedium)
        part.name?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
    }
}
