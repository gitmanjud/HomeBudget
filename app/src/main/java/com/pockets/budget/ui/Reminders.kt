@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pockets.budget.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_MILLIS = 86_400_000L
private val FullDate get() = dates("d MMM yyyy")

private val Clock get() = dates("h:mm a")

private fun months(n: Int) = if (n == 1) tr("1 month") else tr("{} months", n)

@Composable
fun RemindersScreen(s: BudgetState, today: LocalDate, onBack: () -> Unit, onMessage: (String) -> Unit, onChange: (BudgetState, String) -> Unit) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<DateReminder?>(null) }
    val blocked = "Allow notifications for Home Budget in phone settings to get reminders."
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) onMessage(blocked) }
    Column {
        TopBar("Reminders", onBack = onBack)
        Page {
            s.reminders.sortedBy { it.day }.forEach { r ->
                ReminderCard(r, today, { editing = r }) {
                    val next = s.withReminderDone(r.id, today)
                    val again = next.reminders.find { it.id == r.id }
                    onChange(next, if (again == null) tr("{} done", r.name) else tr("Next {}: {}", r.name, again.date.format(FullDate)))
                }
            }
            if (s.reminders.isEmpty()) Panel(padding = 24.dp) {
                Section("No reminders yet")
                T("Add one for the gas cylinder, a bill or a recharge.", color = C.muted)
            }
            OutlinedButton(
                { editing = DateReminder(0, "", today.plusMonths(3).toEpochDay()) }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp), border = BorderStroke(1.5.dp, C.accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = C.accentInk),
            ) {
                Icon(Icons.Rounded.Add, null)
                T("Add a reminder", 15.sp, 700, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
    editing?.let { start ->
        ReminderDialog(start, today, { editing = null }, { editing = null; onChange(s.withoutReminder(start.id), tr("{} removed", start.name)) }) {
            editing = null
            onChange(s.withReminder(it), tr("{} saved", it.name))
            if (!canNotify(context)) {
                if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else onMessage(blocked)
            }
        }
    }
}

@Composable
private fun ReminderCard(r: DateReminder, today: LocalDate, onEdit: () -> Unit, onDone: () -> Unit) = Panel(padding = 0.dp) {
    Row(
        Modifier.clickable(onClickLabel = "Edit reminder", onClick = onEdit).padding(18.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(r.name, 17.sp, 800, maxLines = 1)
            val late = r.date < today
            T("${r.date.format(FullDate)}, ${r.time.format(Clock)} · ${r.whenText(today)}", 14.sp, if (late) 600 else 400, if (late) C.over else C.muted)
        }
        PinkButton("Done", onClick = onDone)
    }
}

@Composable
private fun ReminderDialog(start: DateReminder, today: LocalDate, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (DateReminder) -> Unit) {
    var r by remember { mutableStateOf(start) }
    var picking by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card,
        title = { Section(if (start.id == 0L) "New reminder" else "Edit reminder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    r.name, { r = r.copy(name = it.take(30)) }, Modifier.fillMaxWidth(), label = { T("Name, like Gas cylinder", 13.sp) },
                    singleLine = true, shape = RoundedCornerShape(12.dp), textStyle = TextStyle(fontSize = 16.sp, color = C.ink),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                T("Date and time", 14.sp, 600)
                SoftButton(r.date.format(FullDate), Modifier.fillMaxWidth(), Icons.Rounded.CalendarMonth) { picking = true }
                SoftButton(r.time.format(Clock), Modifier.fillMaxWidth(), Icons.Rounded.Schedule) { pickingTime = true }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        val day = today.plusMonths(n.toLong()).toEpochDay()
                        Choice(tr("In {}", months(n)), r.day == day) { r = r.copy(day = day) }
                    }
                }
                T("Remind me", 14.sp, 600)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 3, 2, 1, 0).forEach { n ->
                        val label = when (n) { 0 -> "Same day"; 1 -> "1 day before"; else -> tr("{} days before", n) }
                        Choice(label, n in r.before) { r = r.copy(before = if (n in r.before) r.before - n else r.before + n) }
                    }
                }
                T("After it is done, start again", 14.sp, 600)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 3, 6, 12).forEach { n ->
                        Choice(if (n == 0) "No" else tr("For {}", months(n)), r.repeatMonths == n) { r = r.copy(repeatMonths = n) }
                    }
                }
                if (start.id != 0L) TextButton({ if (confirmRemove) onRemove() else confirmRemove = true }, contentPadding = PaddingValues(0.dp)) {
                    T(if (confirmRemove) "Tap again to remove" else "Remove reminder", 14.sp, 700, C.over)
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(r.copy(name = r.name.trim())) }, enabled = r.name.isNotBlank() && r.before.isNotEmpty()) { T("Save reminder", 15.sp, 700) }
        },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    )
    if (pickingTime) {
        val clock = rememberTimePickerState(r.time.hour, r.time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickingTime = false }, containerColor = C.card,
            title = { Section("Remind me at") },
            text = { Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) { TimePicker(clock) } },
            confirmButton = {
                TextButton({ r = r.copy(minutes = clock.hour * 60 + clock.minute); pickingTime = false }) { T("Use this time", 15.sp, 700) }
            },
            dismissButton = { TextButton({ pickingTime = false }) { T("Cancel", 15.sp, 600) } },
        )
    }
    if (picking) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = r.day * DAY_MILLIS,
            yearRange = minOf(r.date.year, today.year)..today.year + 10,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MILLIS >= today.toEpochDay()
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({ picker.selectedDateMillis?.let { r = r.copy(day = it / DAY_MILLIS) }; picking = false }) { T("Use this date", 15.sp, 700) }
            },
            dismissButton = { TextButton({ picking = false }) { T("Cancel", 15.sp, 600) } },
        ) { DatePicker(picker) }
    }
}
