package com.meamank.pixelsms.ui.messages

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.core.util.MessageClipboard
import com.meamank.pixelsms.data.messages.MessageDelivery

fun deliveryLabel(value: MessageDelivery): String = when (value) {
    MessageDelivery.RECEIVED -> "Received"
    MessageDelivery.SENT -> "Sent"
    MessageDelivery.DELIVERED -> "Delivered"
    MessageDelivery.DELIVERY_PENDING -> "Sent · awaiting delivery report"
    MessageDelivery.DELIVERY_FAILED -> "Delivery failed"
    MessageDelivery.FAILED -> "Failed to send"
    MessageDelivery.SENDING -> "Sending"
    MessageDelivery.QUEUED -> "Queued"
    MessageDelivery.DOWNLOAD_PENDING -> "Waiting for MMS download"
    MessageDelivery.UNKNOWN -> "Unknown"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageDetailsSheet(message: ConversationMessage, threadAddress: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun date(time: Long) = "${AppDateTimeFormatter.formatDate(context, time)} at ${AppDateTimeFormatter.formatTime(context, time)}"
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
            .padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("Message Details", style = MaterialTheme.typography.headlineSmall)
            Text("SIM: ${message.simName ?: "Unavailable"}", style = MaterialTheme.typography.bodyLarge)
            val address = message.address?.takeIf { it.isNotBlank() } ?: threadAddress
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val addressColor = MaterialTheme.colorScheme.primary
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    append("${if (message.isOutgoing) "To" else if (message.address == null && ',' in threadAddress) "Participants" else "From"}: ")
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = addressColor))
                    append(address.ifBlank { "Unknown sender" }); pop()
                }, Modifier.weight(1f))
                if (address.isNotBlank()) OutlinedButton(onClick = { MessageClipboard.copy(context, "Address", address) }) { Text("Copy") }
            }
            HorizontalDivider()
            if (message.isOutgoing) {
                val actual = message.sentTimestampMillis
                Text(if (actual != null) "Sent: ${date(actual)}" else "Submitted: ${date(message.timestampMillis)}")
            } else {
                message.sentTimestampMillis?.let { Text("Sent: ${date(it)}") }
                Text("Received: ${date(message.timestampMillis)}")
            }
            HorizontalDivider()
            Text("Delivery Status: ${deliveryLabel(message.delivery)}")
            HorizontalDivider()
            Text("Type: ${message.transport.name}")
            if (message.subscriptionId >= 0) Text("Subscription ID: ${message.subscriptionId}", style = MaterialTheme.typography.bodySmall)
            if (message.errorCode != null && message.errorCode != 0) Text("Error code: ${message.errorCode}")
        }
    }
}
