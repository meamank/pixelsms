package com.meamank.pixelsms.ui.messages

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import java.util.Calendar

/**
 * Presets plus a platform date/time picker. Scheduling is intentionally
 * text-only for now: attachment bytes would have to be retained separately
 * until the send happens.
 */
@Composable
fun ScheduleSendDialog(
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val context = LocalContext.current
    val now = remember { System.currentTimeMillis() }
    val inOneHour = remember(now) { now + 60L * 60L * 1000L }
    val tomorrowAtNine = remember(now) { tomorrowAtNine(now) }
    var selectedAt by remember { mutableStateOf(inOneHour) }
    var custom by remember { mutableStateOf(false) }
    val formatted = remember(selectedAt) {
        AppDateTimeFormatter.formatDate(context, selectedAt) + " " +
            AppDateTimeFormatter.formatTime(context, selectedAt)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.messages_schedule_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.messages_schedule_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ScheduleOption(
                    label = stringResource(R.string.messages_schedule_in_hour),
                    selected = !custom && selectedAt == inOneHour,
                ) {
                    selectedAt = inOneHour
                    custom = false
                }
                ScheduleOption(
                    label = stringResource(R.string.messages_schedule_tomorrow),
                    selected = !custom && selectedAt == tomorrowAtNine,
                ) {
                    selectedAt = tomorrowAtNine
                    custom = false
                }
                ScheduleOption(
                    label = if (custom) {
                        stringResource(R.string.messages_schedule_selected, formatted)
                    } else {
                        stringResource(R.string.messages_schedule_custom)
                    },
                    selected = custom,
                ) {
                    openDateTimePicker(context, selectedAt) { picked ->
                        selectedAt = picked
                        custom = true
                    }
                }
                if (selectedAt <= System.currentTimeMillis()) {
                    Text(
                        stringResource(R.string.messages_schedule_future),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedAt > System.currentTimeMillis(),
                onClick = { onConfirm(selectedAt) },
            ) { Text(stringResource(R.string.messages_schedule_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.messages_schedule_cancel))
            }
        },
    )
}

@Composable
private fun ScheduleOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun openDateTimePicker(context: Context, initialMillis: Long, onPicked: (Long) -> Unit) {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = initialMillis
        if (timeInMillis <= System.currentTimeMillis()) {
            timeInMillis = System.currentTimeMillis() + 60L * 60L * 1000L
        }
    }
    val dateDialog = DatePickerDialog(
        context,
        { _, year, month, day ->
            val chosen = (calendar.clone() as Calendar).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
            }
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    chosen.set(Calendar.HOUR_OF_DAY, hour)
                    chosen.set(Calendar.MINUTE, minute)
                    chosen.set(Calendar.SECOND, 0)
                    chosen.set(Calendar.MILLISECOND, 0)
                    onPicked(chosen.timeInMillis)
                },
                chosen.get(Calendar.HOUR_OF_DAY),
                chosen.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(context),
            ).show()
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH),
    )
    dateDialog.datePicker.minDate = System.currentTimeMillis() - 1000
    dateDialog.show()
}

private fun tomorrowAtNine(nowMillis: Long): Long =
    (Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }).timeInMillis
