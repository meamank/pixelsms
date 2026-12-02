package com.meamank.pixelsms.ui.messages


import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import android.text.SpannableString
import android.text.style.URLSpan
import android.text.util.Linkify
import androidx.core.text.util.LinkifyCompat
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.messages.MessageDelivery

@Composable
fun MessageBubble(
    message: ConversationMessage,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    starred: Boolean = false,
    actionPopup: @Composable () -> Unit = {}
){
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var pendingLink by remember(message) { mutableStateOf<String?>(null) }
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
    ) {
        val bubbleMaxWidth = maxWidth * 0.85f

        val bubbleShape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp,
                bottomStart = if (message.isOutgoing) 24.dp else 6.dp,
                bottomEnd = if (message.isOutgoing) 6.dp else 24.dp
            )

        Surface(
            modifier = Modifier
                .align(
                    if (message.isOutgoing) Alignment.CenterEnd
                                else Alignment.CenterStart
                )
                .widthIn(max = bubbleMaxWidth)
                .clip(bubbleShape)
                .then(if (onClick != null || onLongClick != null) Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick) else Modifier),
            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            shape = bubbleShape,
            color = if (message.isOutgoing){
                MaterialTheme.colorScheme.tertiaryContainer
            }else{
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (message.isOutgoing) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val linkColor = MaterialTheme.colorScheme.primary
                val linkedBody = remember(message.body, linkColor) {
                    val text = SpannableString(message.body)
                    LinkifyCompat.addLinks(text, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS)
                    buildAnnotatedString {
                        append(message.body)
                        text.getSpans(0, text.length, URLSpan::class.java).forEach { span ->
                            if (span.url.startsWith("https://") || span.url.startsWith("http://") ||
                                span.url.startsWith("mailto:") || span.url.startsWith("tel:")) {
                                val url = span.url
                                addLink(LinkAnnotation.Clickable(
                                    tag = url,
                                    styles = TextLinkStyles(style = SpanStyle(
                                        color = linkColor, textDecoration = TextDecoration.Underline)),
                                    linkInteractionListener = LinkInteractionListener { pendingLink = url },
                                ), text.getSpanStart(span), text.getSpanEnd(span))
                            }
                        }
                    }
                }
                if (message.body.isNotBlank()) Text(
                    text = linkedBody,
                    style = MaterialTheme.typography.bodyLarge
                )
                val otp = remember(message.body) { if (!message.isOutgoing) OtpExtractor.extract(message.body) else null }
                if (otp != null) AssistChip(onClick = {
                    com.meamank.pixelsms.core.util.MessageClipboard.copy(context, "Verification code", otp)
                }, label = { Text("$otp · Copy code") })
                message.attachments.forEach { MessageAttachment(it) }
                val status = when (message.delivery) {
                    MessageDelivery.FAILED -> R.string.messages_failed
                    MessageDelivery.SENDING -> R.string.messages_sending
                    MessageDelivery.QUEUED -> R.string.messages_queued
                    MessageDelivery.DOWNLOAD_PENDING -> R.string.messages_download_pending
                    MessageDelivery.DELIVERY_FAILED -> R.string.messages_delivery_failed
                    MessageDelivery.DELIVERY_PENDING -> null
                    else -> null
                }
                status?.let { Text(stringResource(it), style = MaterialTheme.typography.labelSmall,
                    color = if (message.delivery in listOf(MessageDelivery.FAILED, MessageDelivery.DELIVERY_FAILED)) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(modifier = Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (selected) Icon(painterResource(R.drawable.select_message), "Selected", Modifier.size(16.dp))
                    if (starred) Icon(painterResource(R.drawable.star_filled), "Starred", Modifier.size(14.dp))
                    Text(AppDateTimeFormatter.formatTime(context, message.timestampMillis), style = MaterialTheme.typography.labelSmall)
                    Text(message.simName ?: "SIM unavailable", modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall)
                    if (message.isOutgoing && message.delivery in setOf(MessageDelivery.SENT, MessageDelivery.DELIVERY_PENDING, MessageDelivery.DELIVERED)) {
                        Icon(painterResource(if (message.delivery == MessageDelivery.DELIVERED) R.drawable.done_all else R.drawable.check),
                            if (message.delivery == MessageDelivery.DELIVERED) "Delivered" else "Sent", Modifier.size(16.dp))
                    }
                }
            }
        }
        actionPopup()
    }

    pendingLink?.let { link ->
        val title = when {
            link.startsWith("tel:") -> R.string.messages_open_phone_title
            link.startsWith("mailto:") -> R.string.messages_open_email_title
            else -> R.string.messages_open_link_title
        }
        AlertDialog(
            onDismissRequest = { pendingLink = null },
            title = { Text(stringResource(title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.messages_open_link_message))
                    Text(
                        text = link,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingLink = null
                    runCatching { uriHandler.openUri(link) }
                }) { Text(stringResource(R.string.messages_open_link_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLink = null }) {
                    Text(stringResource(R.string.messages_open_link_cancel))
                }
            },
        )
    }
}
