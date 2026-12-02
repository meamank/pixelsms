package com.meamank.pixelsms.ui.messages

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.ui.res.stringResource
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ConversationRow(
    conversation: MessageConversation,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick:() -> Unit,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
){
    val context = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = null,
                onLongClickLabel = if (onLongClick != null) {
                    stringResource(R.string.messages_select_conversation)
                } else {
                    null
                },
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true){
                stateDescription = if (conversation.isUnread) "Unread" else "Read"
            },
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(
                space = 12.dp
            ),

        ) {
            ConversationAvatar(
                address = conversation.address,
                sender = conversation.sender,
                photoUri = conversation.photoUri,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = conversation.sender,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (conversation.isUnread) FontWeight.Bold else FontWeight.Normal
                )
                Text(
                    text = conversation.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(
                   space =  16.dp
                ),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = AppDateTimeFormatter.formatInboxTimestamp(
                        timestampMillis = conversation.timestampMillis,
                        context = context
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1

                )
                if (selected) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = stringResource(R.string.messages_selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else if (conversation.isUnread){
                    Box(
                        modifier = Modifier.size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
            trailingContent?.let { action ->
                Box(modifier = Modifier.align(Alignment.CenterVertically)) { action() }
            }
        }
    }
}

