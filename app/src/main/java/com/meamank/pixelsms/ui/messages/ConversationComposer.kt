package com.meamank.pixelsms.ui.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConversationComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    sendEnabled: Boolean = true,
    inputEnabled: Boolean = true,
    attachments: List<SelectedAttachment> = emptyList(),
    attachmentPicker: AttachmentPicker? = null,
    onRemoveAttachment: (SelectedAttachment) -> Unit = {},
    onSchedule: (() -> Unit)? = null,
    scheduleEnabled: Boolean = true,
){
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            AttachmentStrip(
                attachments = attachments,
                onRemove = onRemoveAttachment,
                enabled = inputEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = draft,
                    enabled = inputEnabled,
                    onValueChange = onDraftChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message...") },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(28.dp),
                    minLines = 1,
                    maxLines = 4,
                    leadingIcon = attachmentPicker?.let { picker ->
                        {
                            AttachmentInput(
                                picker = picker,
                                enabled = inputEnabled,
                            )
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                if (onSchedule != null) {
                    IconButton(
                        onClick = onSchedule,
                        enabled = inputEnabled && scheduleEnabled,
                    ) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = stringResource(R.string.messages_schedule_action),
                        )
                    }
                }
                FilledIconButton(
                    modifier= Modifier.size(56.dp),
                    onClick = onSend,
                    shapes = IconButtonDefaults.shapes(
                        shape = MaterialShapes.Square.toShape(),
                        pressedShape = MaterialShapes.Circle.toShape(),
                    ),
                    enabled = sendEnabled && (draft.isNotBlank() || attachments.isNotEmpty())
                ) {
                    Icon(
                        painter = painterResource(R.drawable.send),
                        contentDescription = "send message"
                    )
                }
            }
        }
    }
}
