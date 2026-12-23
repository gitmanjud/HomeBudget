@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pockets.budget.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import com.pockets.budget.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private const val DAY_MILLIS = 86_400_000L
private val LongDate get() = dates("EEE, d MMM yyyy")
private val Clock get() = dates("h:mm a")

/** Picks a day between [first] and [last], both epoch days. */
@Composable
fun DayPickerDialog(day: Long, first: Long, last: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = day.coerceIn(first, last) * DAY_MILLIS,
        yearRange = LocalDate.ofEpochDay(first).year..LocalDate.ofEpochDay(last).year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MILLIS in first..last
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ picker.selectedDateMillis?.let { onPick(it / DAY_MILLIS) }; onDismiss() }) { T("Use this date", 15.sp, 700) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    ) { DatePicker(picker) }
}

/** The 1-9, 0 and delete keys. [corner] fills the bottom-left key. */
@Composable
private fun NumberPad(digits: String, onChange: (String) -> Unit, corner: @Composable (Modifier) -> Unit = { Spacer(it) }) {
    val haptics = LocalHapticFeedback.current
    fun add(d: Char) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (digits.length < 7) onChange((digits + d).trimStart('0'))
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("123", "456", "789").forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { d -> Key(Modifier.weight(1f), "$d", onClick = { add(d) }) { T("$d", 23.sp, 600) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            corner(Modifier.weight(1f))
            Key(Modifier.weight(1f), "0", onClick = { add('0') }) { T("0", 23.sp, 600) }
            Key(Modifier.weight(1f), "Delete digit", quiet = true, onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(digits.dropLast(1))
            }) { Icon(Icons.AutoMirrored.Rounded.Backspace, null) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Opens the phone's voice typing in the app's language. Call the result with a hint to show. */
@Composable
fun rememberVoice(onMessage: (String) -> Unit, onHeard: (List<String>) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            if (heard.isNotEmpty()) onHeard(heard)
        }
    }
    return { hint ->
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Lang.current.speech)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr(hint))
        try { launcher.launch(ask) } catch (e: ActivityNotFoundException) { onMessage("Voice typing isn't available on this phone.") }
    }
}

@Composable
private fun MicKey(modifier: Modifier, onClick: () -> Unit) =
    Key(modifier, "Speak the amount", quiet = true, onClick = onClick) {
        Box(Modifier.size(40.dp).background(AccentBrush, CircleShape), Alignment.Center) { Icon(Icons.Rounded.Mic, null, Modifier.size(21.dp), tint = Color.White) }
    }

/** Closes the keyboard so the number pad comes back. */
@Composable
private fun rememberHideKeyboard(): () -> Unit {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return { focus.clearFocus(); keyboard?.hide() }
}

/** A white note box with a mic. */
@Composable
private fun NoteField(value: String, onChange: (String) -> Unit, hint: String, onDone: () -> Unit, onMic: (() -> Unit)?) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().soft(shape, 4.dp).clip(shape).background(C.card).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value, { onChange(it.take(60)) }, Modifier.weight(1f).padding(vertical = 16.dp),
            singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = C.ink), cursorBrush = SolidColor(C.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { inner -> Box { if (value.isEmpty()) T(hint, 16.sp, color = C.muted, maxLines = 1); inner() } },
        )
        if (onMic != null) MicButton(38.dp, "Speak the note", onMic)
    }
}

@Composable
fun MicButton(size: Dp, name: String, onClick: () -> Unit) = Box(
    Modifier.size(size).clip(CircleShape).background(AccentBrush).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = tr(name) },
    Alignment.Center,
) { Icon(Icons.Rounded.Mic, null, Modifier.size(size * 0.52f), tint = Color.White) }

// ---------- Add or take out money: pockets, savings and long-term ----------

@Composable
fun MoneyScreen(
    title: String, old: MoneyEntry?, startAdd: Boolean, outWord: String,
    boxes: List<Pocket>, startBox: Long, room: (box: Long) -> Long?,
    firstDay: Long, lastDay: Long, today: LocalDate,
    onClose: () -> Unit, onSave: (amount: Long, note: String, day: Long, box: Long) -> Unit, onDelete: () -> Unit,
    onMessage: (String) -> Unit,
    /** Only money going out, like long-term spending. */
    spendOnly: Boolean = false, noteLabel: String? = null,
) {
    var digits by rememberSaveable { mutableStateOf(old?.amount?.let { abs(it).toString() } ?: "") }
    // The button that opened this screen decides: no switch here.
    val adding = old?.let { it.amount > 0 } ?: startAdd
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var day by rememberSaveable { mutableLongStateOf(old?.day ?: today.toEpochDay().coerceIn(firstDay, lastDay)) }
    var box by rememberSaveable { mutableLongStateOf(startBox) }
    var pickingDate by remember { mutableStateOf(false) }
    val hide = rememberHideKeyboard()
    val typing = WindowInsets.isImeVisible
    val amount = digits.toLongOrNull() ?: 0
    val max = if (adding) null else room(box)
    val tooMuch = max != null && amount > max
    val voice = rememberVoice(onMessage) { heard ->
        val parsed = heard.firstNotNullOfOrNull(::parseSpoken)
        if (parsed == null) onMessage("I didn't hear an amount. Try \"450 vegetables\".")
        else { digits = parsed.first.toString(); if (parsed.second.isNotBlank()) note = parsed.second }
    }
    val noteVoice = rememberVoice(onMessage) { heard -> heard.firstOrNull()?.let { note = it.take(60).replaceFirstChar { c -> c.uppercase() } } }
    val picked = boxes.find { it.id == box }
    val brush = when {
        spendOnly -> picked?.let { hueOf(it).brush() } ?: AccentBrush
        adding -> GreenBrush
        else -> AccentBrush
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ColorHeader(brush) {
            TopBar(title, close = true, onHeader = true, onBack = onClose) {
                if (old != null) CircleButton(Icons.Rounded.DeleteOutline, "Delete", onHeader = true, onClick = onDelete)
            }
            T(
                (if (amount == 0L || spendOnly) "" else if (adding) "+" else "−") + rupees(amount), 52.sp, 800,
                Color.White.copy(alpha = if (amount == 0L) 0.7f else 1f),
                Modifier.fillMaxWidth().clickable(onClickLabel = "Change amount", onClick = hide).padding(top = 2.dp, bottom = 4.dp),
                TextAlign.Center, 1, true,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            if (boxes.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                boxes.forEach { b -> PocketPick(b, b.id == box) { box = b.id } }
            }
            NoteField(note, { note = it }, tr(noteLabel ?: "Note"), hide) { hide(); noteVoice("Say the note") }
            Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                SmallChip(dayName(day, today), Icons.Rounded.CalendarMonth, name = "Change date") { hide(); pickingDate = true }
            }
            if (tooMuch) T(tr("Only {} is there", rupees(max!!.coerceAtLeast(0))), 14.sp, 600, C.over, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
            if (!typing) NumberPad(digits, { digits = it }) { m -> MicKey(m) { hide(); voice("Say it like \"450 school fees\"") } }
            val label = when {
                amount == 0L -> "Enter an amount"
                old != null -> "Save changes"
                spendOnly -> "Save"
                adding -> tr("Add {}", rupees(amount))
                else -> tr(outWord) + " " + rupees(amount)
            }
            BigButton(label, amount > 0 && !tooMuch && (boxes.isEmpty() || picked != null), color = if (adding && !spendOnly) C.good else C.accent) {
                onSave(if (adding || spendOnly) amount else -amount, note.trim(), day, box)
            }
        }
    }
    if (pickingDate) DayPickerDialog(day, firstDay, lastDay, { pickingDate = false }) { day = it }
}

@Composable
fun AmountField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, digits: Int = 7) = OutlinedTextField(
    value, { new -> onChange(new.filter { it in '0'..'9' }.trimStart('0').take(digits)) }, modifier,
    label = label?.let { { T(it, 13.sp) } }, prefix = { T("₹", 15.sp, color = C.muted) }, placeholder = { T("0", 16.sp, color = C.muted) },
    singleLine = true, shape = RoundedCornerShape(12.dp),
    textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = C.ink),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
)

// ---------- Add or edit an expense ----------

@Composable
fun AddScreen(
    s: BudgetState, today: LocalDate, editId: Long, startPocket: Long,
    onClose: () -> Unit, onSave: (Expense) -> Unit, onDelete: (Long) -> Unit, onMessage: (String) -> Unit,
) {
    val old = remember(editId) { s.expenses.find { it.id == editId } }
    var digits by rememberSaveable { mutableStateOf(old?.amount?.toString() ?: "") }
    var pocketId by rememberSaveable {
        mutableLongStateOf(old?.pocketId ?: startPocket.takeIf { id -> s.pockets.any { it.id == id } } ?: s.pockets.firstOrNull()?.id ?: 0)
    }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var day by rememberSaveable { mutableLongStateOf(old?.day ?: today.toEpochDay()) }
    var method by rememberSaveable { mutableStateOf(old?.method ?: s.expenses.lastOrNull()?.method ?: PayMethod.UPI) }
    var repeats by rememberSaveable { mutableStateOf(old?.repeatDay != null) }
    var pickingDate by remember { mutableStateOf(false) }
    var methods by remember { mutableStateOf(false) }
    val amount = digits.toLongOrNull() ?: 0
    val hide = rememberHideKeyboard()
    val typing = WindowInsets.isImeVisible

    val voice = rememberVoice(onMessage) { heard ->
        val parsed = heard.firstNotNullOfOrNull(::parseSpoken)
        if (parsed == null) onMessage("I didn't hear an amount. Try \"450 vegetables\".")
        else { digits = parsed.first.toString(); if (parsed.second.isNotBlank()) note = parsed.second }
    }
    val noteVoice = rememberVoice(onMessage) { heard -> heard.firstOrNull()?.let { note = it.take(60).replaceFirstChar { c -> c.uppercase() } } }

    // Pockets can be removed later; an old expense still shows the pocket it came from.
    val choices = s.pockets.let { list ->
        if (old != null && list.none { it.id == old.pocketId }) listOfNotNull(s.pocket(old.pocketId)) + list else list
    }
    val pocket = choices.find { it.id == pocketId }

    Column(Modifier.fillMaxSize().imePadding()) {
        ColorHeader(AccentBrush) {
            TopBar(if (old == null) "Spend" else "Edit", close = true, onHeader = true, onBack = onClose) {
                if (old != null) CircleButton(Icons.Rounded.DeleteOutline, "Delete expense", onHeader = true) { onDelete(old.id) }
            }
            T(
                rupees(amount), 54.sp, 800, Color.White.copy(alpha = if (amount == 0L) 0.7f else 1f),
                Modifier.fillMaxWidth().clickable(onClickLabel = "Change amount", onClick = hide).padding(top = 2.dp, bottom = 4.dp),
                TextAlign.Center, 1, true,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                choices.forEach { p -> PocketPick(p, p.id == pocketId) { pocketId = p.id } }
            }
            NoteField(note, { note = it }, tr("Note"), hide) { hide(); noteVoice("What did you buy?") }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                SmallChip(dayName(day, today), Icons.Rounded.CalendarMonth, name = "Change date") { hide(); pickingDate = true }
                Box {
                    SmallChip(tr(method.label) + " ▾", name = "How you paid") { methods = true }
                    DropdownMenu(methods, { methods = false }, containerColor = C.card) {
                        PayMethod.entries.forEach {
                            DropdownMenuItem(text = { T(it.label, 15.sp, if (it == method) 700 else 400) }, onClick = { method = it; methods = false })
                        }
                    }
                }
                SmallChip(if (repeats) tr("Monthly") else "", Icons.Rounded.Repeat, repeats, "Repeat every month") { repeats = !repeats }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
            if (!typing) NumberPad(digits, { digits = it }) { m -> MicKey(m) { hide(); voice("Say it like \"450 vegetables\"") } }
            val label = when {
                amount == 0L -> "Enter an amount"
                old != null -> "Save changes"
                else -> "Save"
            }
            BigButton(label, amount > 0 && pocket != null) {
                val date = LocalDate.ofEpochDay(day)
                val repeatDay = if (!repeats) null else if (old?.day == day && old.repeatDay != null) old.repeatDay else date.dayOfMonth
                onSave(Expense(old?.id ?: 0, pocketId, amount, note.trim(), day, method, repeatDay))
            }
        }
    }

    if (pickingDate) DayPickerDialog(day, s.periods.first().start, today.toEpochDay(), { pickingDate = false }) { day = it }
}

@Composable
private fun Key(modifier: Modifier, name: String, quiet: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) = Box(
    modifier.height(50.dp).then(if (quiet) Modifier else Modifier.soft(RoundedCornerShape(16.dp), 2.dp)).clip(RoundedCornerShape(16.dp))
        .then(if (quiet) Modifier else Modifier.background(C.card))
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name },
    Alignment.Center,
) { content() }

@Composable
private fun SwitchRow(title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        T(title, 15.sp, 600)
        if (detail != null) T(detail, 12.sp, color = C.muted)
    }
    Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = C.accent, checkedThumbColor = C.onAccent))
}

// ---------- Forms that slide up ----------

/** A form that slides up from the bottom, with Cancel and [action] under it. */
@Composable
fun FormSheet(title: String, action: String, enabled: Boolean, onDismiss: () -> Unit, onDone: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.card) {
        Column(Modifier.imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
            T(title, 20.sp, 700, maxLines = 1)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp), content = content)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(C.accentSoft).clickable(role = Role.Button, onClick = onDismiss),
                    Alignment.Center,
                ) { T("Cancel", 16.sp, 700, C.accentInk, maxLines = 1) }
                BigButton(action, enabled, Modifier.weight(2f), onClick = onDone)
            }
        }
    }
}

/** One row of pictures to slide through, starting at the chosen one. */
@Composable
fun IconRow(icon: String, hue: Hue, onPick: (String) -> Unit) {
    val keys = remember { PocketIcons.keys.toList() }
    val list = rememberLazyListState((keys.indexOf(icon) - 1).coerceAtLeast(0))
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(keys) { key ->
            val on = icon == key
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(hue.soft).border(3.dp, if (on) hue.solid else hue.soft, CircleShape)
                    .selectable(on, role = Role.RadioButton) { onPick(key) }.semantics { contentDescription = "$key icon" },
                Alignment.Center,
            ) { PocketArt(key, hue, 32.dp) }
        }
    }
}

/** What happens to a pocket's unspent money: Next month, Savings (and which box) or Nothing. */
@Composable
private fun LeftoverPick(p: Pocket, rule: Leftover, boxes: List<Pocket>, onChange: (Pocket) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    T("Money left at month end", 13.sp, 500, C.muted)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Leftover.entries.forEach { o -> Choice(o.label, o == rule) { onChange(p.copy(leftover = o)) } }
    }
    if (rule == Leftover.SAVINGS && boxes.size > 1) {
        val box = boxes.find { it.id == p.into } ?: boxes.first()
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            boxes.forEach { b -> Choice(b.name, b.id == box.id) { onChange(p.copy(leftover = rule, into = b.id)) } }
        }
    }
}

// ---------- Settings ----------

@Composable
fun SettingsScreen(s: BudgetState, onBack: () -> Unit, onMessage: (String) -> Unit, onSave: (Settings) -> Unit) {
    val context = LocalContext.current
    val settings = s.settings
    var pickingStart by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var languages by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        onSave(settings.copy(reminder = ok))
        if (!ok) onMessage("Allow notifications for Home Budget in phone settings to get reminders.")
    }
    fun remind(on: Boolean) = when {
        !on || canNotify(context) -> onSave(settings.copy(reminder = on))
        Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else -> onMessage("Allow notifications for Home Budget in phone settings to get reminders.")
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp),
        ) {
            Panel(padding = 0.dp) {
                SettingRow(Icons.Rounded.CalendarMonth, Color(0xFF1F6FC4), Color(0xFFE6F0FF), "Month starts", { pickingStart = true }) {
                    T(ordinal(settings.startDay), 16.sp, 800, C.accent)
                }
                HorizontalDivider(color = C.line.copy(alpha = 0.6f))
                SettingRow(Icons.Rounded.Warning, Color(0xFF8A6500), Color(0xFFFFF3C4), "Low money alert", { onSave(settings.copy(warn = !settings.warn)) }) {
                    PinkSwitch(settings.warn)
                }
                HorizontalDivider(color = C.line.copy(alpha = 0.6f))
                ColorRow(settings.color) { onSave(settings.copy(color = it)) }
                HorizontalDivider(color = C.line.copy(alpha = 0.6f))
                val at = LocalTime.of(settings.reminderAt / 60, settings.reminderAt % 60)
                SettingRow(Icons.Rounded.Alarm, C.accent, C.accentSoft, "Reminder", { remind(!settings.reminder) }) {
                    if (settings.reminder) T(
                        at.format(Clock), 15.sp, 800, C.accent,
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = tr("Change time")) { pickingTime = true }.padding(8.dp, 6.dp),
                    )
                    PinkSwitch(settings.reminder)
                }
                HorizontalDivider(color = C.line.copy(alpha = 0.6f))
                SettingRow(Icons.Rounded.Language, C.good, C.goodSoft, "Language", { languages = true }) {
                    Box {
                        Text(settings.language.label + "  ▾", color = C.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        DropdownMenu(languages, { languages = false }, containerColor = C.card) {
                            Language.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.label, fontSize = 17.sp, fontWeight = if (lang == settings.language) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { languages = false; if (lang != settings.language) onSave(settings.copy(language = lang)) },
                                )
                            }
                        }
                    }
                }
            }
            Image(
                painterResource(R.drawable.art_girl), null,
                Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp).size(120.dp, 142.dp),
            )
        }
    }
    if (pickingStart) StartDayDialog(settings.startDay, { pickingStart = false }) { onSave(settings.copy(startDay = it)); pickingStart = false }
    if (pickingTime) {
        val clock = rememberTimePickerState(settings.reminderAt / 60, settings.reminderAt % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickingTime = false }, containerColor = C.card,
            title = { Section("Remind me every day at") },
            text = { Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) { TimePicker(clock) } },
            confirmButton = {
                TextButton({ onSave(settings.copy(reminderAt = clock.hour * 60 + clock.minute)); pickingTime = false }) { T("Use this time", 15.sp, 700) }
            },
            dismissButton = { TextButton({ pickingTime = false }) { T("Cancel", 15.sp, 600) } },
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector, ink: Color, soft: Color, title: String, onClick: () -> Unit, end: @Composable RowScope.() -> Unit,
) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(42.dp).background(soft, RoundedCornerShape(14.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = ink) }
    T(title, 16.sp, 600, modifier = Modifier.weight(1f), maxLines = 1)
    end()
}

/** The app's main colour: a title with one round choice for each colour. */
@Composable
private fun ColorRow(color: AppColor, onPick: (AppColor) -> Unit) = Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(C.accentSoft, RoundedCornerShape(14.dp)), Alignment.Center) { Icon(Icons.Rounded.ColorLens, null, Modifier.size(22.dp), tint = C.accent) }
        T("App colour", 16.sp, 600, modifier = Modifier.weight(1f), maxLines = 1)
        T(color.label, 16.sp, 800, C.accent, maxLines = 1)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        AppColor.entries.forEach { c ->
            val on = c == color
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { if (!on) onPick(c) }
                    .semantics { contentDescription = tr(c.label) },
                Alignment.Center,
            ) {
                Box(Modifier.size(38.dp).background(Color(c.argb), CircleShape), Alignment.Center) {
                    if (on) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PinkSwitch(on: Boolean) = Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = C.accent, checkedThumbColor = C.onAccent))

private fun ordinal(d: Int) = "$d" + if (Lang.current != Language.EN) "" else when {
    d in 11..13 -> "th"
    d % 10 == 1 -> "st"
    d % 10 == 2 -> "nd"
    d % 10 == 3 -> "rd"
    else -> "th"
}

/** Every day of the month, 1 to 31. */
@Composable
private fun StartDayDialog(day: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var picked by remember { mutableIntStateOf(day) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card,
        title = { Section("New month starts on") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..31).chunked(7).forEach { week ->
                    Row {
                        week.forEach { d ->
                            val on = d == picked
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(if (on) C.accent else Color.Transparent)
                                    .selectable(on, role = Role.RadioButton) { picked = d },
                                Alignment.Center,
                            ) { T("$d", 15.sp, if (on) 700 else 500, if (on) C.onAccent else C.ink) }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (picked > 28) T("In shorter months it starts on the last day.", 12.sp, color = C.muted, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton({ onPick(picked) }) { T("OK", 15.sp, 700) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    )
}

/** Edits a pocket, or a savings box or long-term section when [kind] is "saving" or "section" (no monthly amount; removing asks twice). */
@Composable
fun PocketDialog(
    start: Pocket, isNew: Boolean, canRemove: Boolean, hasSpending: Boolean,
    onDismiss: () -> Unit, onRemove: () -> Unit, kind: String? = null,
    /** For pockets: the shared month-end rule used until one is chosen, and the savings boxes to choose from. */
    rule: Leftover = Leftover.CARRY, boxes: List<Pocket> = emptyList(),
    onDone: (Pocket) -> Unit,
) {
    var p by remember { mutableStateOf(start) }
    var sure by remember { mutableStateOf(false) }
    val box = kind != null
    val what = kind ?: "pocket"
    FormSheet(if (isNew) "New $what" else "Edit $what", if (isNew) "Add $what" else "Save", p.name.isNotBlank(), onDismiss, { onDone(p.copy(name = p.name.trim())) }) {
        OutlinedTextField(
            p.name, { p = p.copy(name = it.take(16)) }, Modifier.fillMaxWidth(), label = { T("Name", 13.sp) },
            singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words),
        )
        if (!box) AmountField(if (p.budget == 0L) "" else p.budget.toString(), { p = p.copy(budget = it.toLongOrNull() ?: 0) }, Modifier.fillMaxWidth(), "Every month")
        IconRow(p.icon, hueOf(p)) { p = p.copy(icon = it) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            C.hues.forEachIndexed { i, hue ->
                val on = p.color == i
                Box(
                    Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { p = p.copy(color = i) }
                        .semantics { contentDescription = "Colour ${i + 1}" },
                    Alignment.Center,
                ) {
                    Box(Modifier.size(38.dp).background(hue.solid, CircleShape), Alignment.Center) {
                        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = C.card)
                    }
                }
            }
        }
        if (!box) LeftoverPick(p, p.leftover ?: rule, boxes) { p = it }
        if (!isNew && canRemove) {
            if (box) T("Removing it also removes everything added to it.", 12.sp, color = C.muted)
            else if (hasSpending) T("Removing it also hides what was spent from it this month. Older reports keep it.", 12.sp, color = C.muted)
            TextButton({ if (!box || sure) onRemove() else sure = true }, contentPadding = PaddingValues(0.dp)) {
                T(if (sure) "Tap again to remove" else "Remove $what", 14.sp, 700, C.over)
            }
        }
    }
}

// ---------- Speak on Home ----------

/** Shows what was heard on Home as where it goes, amount, add or spend and note, to check before saving. */
@Composable
fun VoiceSheet(
    heard: List<String>, s: BudgetState, onAgain: () -> Unit, onDismiss: () -> Unit,
    onSave: (targetId: Long, amount: Long, adding: Boolean, note: String) -> Unit,
) {
    // The phone offers a few versions of what it heard; use the first one with an amount and a known name.
    val (said, guess) = remember(heard) {
        val all = heard.map { it to guessVoice(it, s) }
        all.firstOrNull { it.second.amount != null && it.second.targetId != null } ?: all.firstOrNull { it.second.amount != null } ?: all.first()
    }
    var adding by remember(heard) { mutableStateOf(guess.adding) }
    var targetId by remember(heard) { mutableStateOf(guess.targetId) }
    // What was heard comes first, so it is never hidden off the side.
    val targets = remember(heard, s) { s.voiceTargets().sortedByDescending { it.id == guess.targetId } }
    var note by remember(heard) { mutableStateOf(guess.note) }
    val amount = guess.amount
    val loan = s.loans.find { it.id == targetId }
    val inBox = s.boxes.any { it.id == targetId }
    val payment = s.payRows.any { it.id == targetId }
    val oneWay = loan != null || payment || s.projects.any { it.id == targetId }
    val moneyIn = if (oneWay) loan?.given == true else adding
    val max = if (loan != null) loan.left else if (inBox && !adding) (s.boxTotals()[targetId] ?: 0).coerceAtLeast(0) else null
    val tooMuch = amount != null && max != null && amount > max
    val hide = rememberHideKeyboard()
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.card) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp).imePadding(), Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.ground).padding(14.dp, 10.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp), tint = C.accent)
                T("“$said”", 14.sp, color = C.muted, maxLines = 2)
            }
            if (amount == null) {
                T("I didn't hear an amount. Try \"Groceries 450 vegetables\".", 15.sp, 600, C.over, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                T((if (moneyIn) "+" else "−") + rupees(amount), 48.sp, 800, if (moneyIn) C.good else C.accentInk, align = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1, tabular = true)
                if (!oneWay) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.ground).padding(4.dp)) {
                    listOf(true, false).forEach { on ->
                        val picked = adding == on
                        Box(
                            Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(if (picked) C.card else Color.Transparent)
                                .selectable(picked, role = Role.Tab) { adding = on },
                            Alignment.Center,
                        ) {
                            T(if (on) "＋ " + tr("Add") else "− " + tr(if (inBox) "Withdraw" else "Spend"), 15.sp, 700, if (!picked) C.muted else if (on) C.good else C.accentInk, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    targets.forEach { p -> PocketPick(p, p.id == targetId) { targetId = p.id } }
                }
                if (tooMuch) T(tr("Only {} is there", rupees(max!!)), 14.sp, 600, C.over, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (loan == null && !payment) NoteField(note, { note = it }, tr("Note"), hide, null)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(C.accentSoft)
                        .clickable(role = Role.Button, onClick = onAgain),
                    Arrangement.Center, Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Mic, null, Modifier.size(20.dp), tint = C.accentInk)
                    T("Again", 16.sp, 700, C.accentInk, Modifier.padding(start = 6.dp), maxLines = 1)
                }
                if (amount != null) BigButton(
                    when {
                        targetId == null -> "Pick one"
                        loan != null -> if (loan.given) "Got it" else "Mark as paid"
                        payment -> "Mark as paid"
                        moneyIn -> tr("Add {}", rupees(amount))
                        inBox -> tr("Withdraw") + " " + rupees(amount)
                        else -> tr("Spend {}", rupees(amount))
                    },
                    targetId != null && !tooMuch, Modifier.weight(2f), if (moneyIn) C.good else C.accent,
                ) { onSave(targetId!!, amount, moneyIn, note.trim()) }
            }
        }
    }
}