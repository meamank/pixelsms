package com.meamank.pixelsms.ui.alerts

import android.app.DatePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.db.ReminderEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

@Composable
fun ReminderEditorDialog(
    existing: ReminderEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, dueDateMs: Long, notes: String?, amount: Double?) -> Unit,
) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    var title by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.bankName.orEmpty())
    }
    var dueDate by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.dueDate)
    }
    var notes by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.label.orEmpty())
    }
    var amount by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.totalDue?.let { formatAmountInput(it) }.orEmpty())
    }
    val amountValue = amount.trim().takeIf(String::isNotEmpty)?.toDoubleOrNull()
    val amountValid = amount.isBlank() || amountValue != null
    val dueLabel = dueDate?.let { AppDateTimeFormatter.formatDate(context, it) }
        ?: stringResource(R.string.reminders_editor_choose_date)

    fun pickDate() {
        val initial = Calendar.getInstance().apply {
            timeInMillis = dueDate ?: System.currentTimeMillis()
            add(Calendar.DAY_OF_YEAR, if (dueDate == null) 0 else 0)
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                dueDate = chosen.timeInMillis
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH),
        ).apply {
            datePicker.minDate = LocalDate.now(zone)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli() - 1000
        }.show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (existing == null) R.string.reminders_editor_new_title
                    else R.string.reminders_editor_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.reminders_editor_name)) },
                    singleLine = true,
                    isError = title.isBlank(),
                    supportingText = if (title.isBlank()) {
                        { Text(stringResource(R.string.reminders_editor_name_required)) }
                    } else null,
                )
                OutlinedButton(
                    onClick = { pickDate() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    Text(
                        text = "  " + dueLabel,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (dueDate == null) {
                    Text(
                        stringResource(R.string.reminders_editor_due_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.reminders_editor_notes)) },
                    maxLines = 3,
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.reminders_editor_amount)) },
                    singleLine = true,
                    isError = !amountValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && dueDate != null && amountValid,
                onClick = {
                    val due = dueDate ?: return@TextButton
                    onSave(
                        title,
                        due,
                        notes.takeIf { it.isNotBlank() },
                        amountValue,
                    )
                },
            ) { Text(stringResource(R.string.reminders_editor_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.reminders_cancel))
            }
        },
    )
}

private fun formatAmountInput(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
