package com.meamank.pixelsms.ui.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Left-swipe reveal with read, archive and delete actions. Horizontal drags
 * are consumed only after horizontal slop, so the inbox still scrolls.
 */
@Composable
fun SwipeActionRow(
    unread: Boolean,
    shape: Shape,
    onToggleRead: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val actionsWidth = 216.dp
    val maxOffset = with(LocalDensity.current) { actionsWidth.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val openThreshold = maxOffset * 0.35f
    val closeAndRun: (() -> Unit) -> Unit = { action ->
        scope.launch {
            offset.animateTo(0f, tween(120))
            action()
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.matchParentSize()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            horizontalArrangement = Arrangement.End,
        ) {
            ActionCell(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = if (unread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                label = stringResource(
                    if (unread) R.string.messages_mark_read else R.string.messages_mark_unread,
                ),
                onClick = { closeAndRun(onToggleRead) },
            )
            ActionCell(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = Icons.Outlined.Archive,
                label = stringResource(R.string.messages_menu_archive),
                onClick = { closeAndRun(onArchive) },
            )
            ActionCell(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                icon = Icons.Outlined.Delete,
                label = stringResource(R.string.messages_delete),
                onClick = { closeAndRun(onDelete) },
            )
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(maxOffset, openThreshold) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                offset.animateTo(
                                    if (offset.value <= -openThreshold) -maxOffset else 0f,
                                    tween(150),
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(0f, tween(150)) }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            offset.snapTo((offset.value + dragAmount).coerceIn(-maxOffset, 0f))
                        }
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
private fun ActionCell(
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(72.dp)
            .fillMaxHeight()
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = contentColor)
    }
}
