package com.meamank.pixelsms.ui.messages

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.meamank.pixelsms.R

@Composable
fun MessageActionPopup(outgoing: Boolean, starred: Boolean, reminderEnabled: Boolean,
    onDismiss: () -> Unit, onCopy: () -> Unit, onForward: () -> Unit, onReminder: () -> Unit,
    onStar: () -> Unit, onSelect: () -> Unit, onInfo: () -> Unit,
    onDelete: () -> Unit = {}, deleteEnabled: Boolean = true) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val gap = with(density) { 8.dp.roundToPx() }
    val maxHeight = with(density) { window.height.toDp() - 24.dp }.coerceAtLeast(48.dp)
    val maxWidth = with(density) { window.width.toDp() - 24.dp }.coerceAtLeast(48.dp)
    Popup(popupPositionProvider = object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
            popupContentSize: IntSize): IntOffset {
            val x = if (outgoing) anchorBounds.right - popupContentSize.width else anchorBounds.left
            val y = when {
                anchorBounds.bottom + gap + popupContentSize.height <= windowSize.height -> anchorBounds.bottom + gap
                anchorBounds.top >= popupContentSize.height + gap -> anchorBounds.top - popupContentSize.height - gap
                else -> (windowSize.height - popupContentSize.height) / 2
            }
            return IntOffset(x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
        }
    }, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 6.dp) {
            Column(Modifier.width(minOf(240.dp, maxWidth)).heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                MessageMenuItem(R.drawable.forward, "Forward", onForward)
                MessageMenuItem(R.drawable.copy, "Copy", onCopy, description = "Copy text")
                MessageMenuItem(if (starred) R.drawable.star_filled else R.drawable.star_outline,
                    if (starred) "Unstar" else "Star", onStar)
                MessageMenuItem(R.drawable.delete, "Delete", onDelete, enabled = deleteEnabled)
                MessageMenuItem(R.drawable.select_message, "Select more", onSelect, description = "Select messages")
                MessageMenuItem(R.drawable.info, "Info", onInfo, description = "Message details")
                MessageMenuItem(R.drawable.notification_bell, "Set reminder", onReminder, enabled = reminderEnabled)
            }
        }
    }
}

@Composable
private fun MessageMenuItem(icon: Int, label: String, onClick: () -> Unit,
    enabled: Boolean = true, description: String = label) {
    DropdownMenuItem(text = { Text(label) }, onClick = onClick, enabled = enabled,
        modifier = Modifier.semantics { contentDescription = description },
        leadingIcon = { Icon(painterResource(icon), null) })
}

@Composable
internal fun ActionIcon(icon: Int, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), label)
    }
}
