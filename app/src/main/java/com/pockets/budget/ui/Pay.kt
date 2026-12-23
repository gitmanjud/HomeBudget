@file:OptIn(ExperimentalMaterial3Api::class)

package com.pockets.budget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import java.time.LocalDate

/** The card on Home: how much is still to pay this month. */
@Composable
fun PayCard(s: BudgetState, onClick: () -> Unit) {
    val rows = s.payRowsFor(s.current)
    val paid = rows.count { it.paidDay != null }
    Panel(padding = 0.dp) {
        Column(Modifier.clickable(onClick = onClick).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(C.goodSoft, CircleShape), Alignment.Center) {
                    Icon(Icons.Rounded.AccountBalanceWallet, null, Modifier.size(25.dp), tint = C.good)
                }
                Column(Modifier.weight(1f)) {
                    T("To pay", 17.sp, 700, maxLines = 1)
                    T(if (rows.isEmpty()) tr("Nothing to pay") else tr("{} of {} paid", paid, rows.size), 13.sp, color = C.muted, maxLines = 1)
                }
                T(countUp(s.toPay(s.current)), 21.sp, 800, C.accentInk, maxLines = 1, tabular = true)
            }
            if (rows.isNotEmpty()) Bar(paidShare(rows), C.good, height = 10.dp)
        }
    }
}

private fun paidShare(rows: List<PayRow>): Float {
    val total = rows.sumOf { it.amount }
    return if (total == 0L) 0f else rows.filter { it.paidDay != null }.sumOf { it.amount }.toFloat() / total
}

/** This month's payments, each with a circle to tap when paid, and their own history. */
@Composable
fun PayScreen(
    s: BudgetState, today: LocalDate, onBack: () -> Unit, onIncome: () -> Unit, onEditIncome: (Long) -> Unit, onChange: (BudgetState, String) -> Unit,
) {
    var index by rememberSaveable(s.periods.size) { mutableIntStateOf(s.periods.lastIndex) }
    var history by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PayRow?>(null) }
    val period = s.periods[index]
    val isNow = index == s.periods.lastIndex
    val rows = s.payRowsFor(period)
    val toPay = rows.filter { it.paidDay == null }.sumOf { it.amount }
    val income = s.incomeIn(period)
    val paid = s.paidIn(period)
    // Pay the usual way: the same as last time.
    val method = s.payRows.filter { it.paidDay != null }.maxByOrNull { it.paidDay!! }?.method ?: PayMethod.UPI

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ColorHeader(HeroBrush) {
            TopBar("To pay", onHeader = true, onBack = onBack) { PeriodPicker(s, index) { index = it } }
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Still to pay", 15.sp, 500, Color.White)
                T(countUp(toPay), 42.sp, 800, Color.White, maxLines = 1, tabular = true)
                if (rows.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Bar(paidShare(rows), Color.White, Color.White.copy(alpha = 0.3f), 10.dp)
                    T(tr("{} of {} paid", rows.count { it.paidDay != null }, rows.size), 14.sp, 500, Color.White, Modifier.padding(top = 8.dp))
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp)) {
            Panel(padding = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sum("Money came", rupees(income), C.good)
                    Sum("Paid", rupees(paid), C.ink)
                    val free = income - paid - toPay
                    Sum("Free after all", if (income == 0L) "–" else rupees(free), if (income > 0 && free < 0) C.over else C.accentInk)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("To pay", !history, Modifier.weight(1f)) { history = false }
                Choice("History", history, Modifier.weight(1f)) { history = true }
            }
            if (history) {
                val lines = s.payLines(period)
                if (lines.isEmpty()) Panel(padding = 24.dp) { Section("Nothing here yet") }
                lines.groupBy { it.day }.forEach { (day, items) ->
                    T(dayName(day, today), 14.sp, 600, C.muted)
                    Panel(padding = 0.dp) {
                        items.forEachIndexed { i, line ->
                            if (i > 0) HorizontalDivider(color = C.line)
                            EntryRow(line.title, line.detail, signed(line.amount), line.art, amountColor = if (line.amount > 0) C.good else C.ink) {
                                if (line.kind == LineKind.INCOME) onEditIncome(line.id) else editing = s.payRows.find { it.id == line.id }
                            }
                        }
                    }
                }
            } else if (rows.isEmpty()) Panel(padding = 24.dp) { Section("Nothing to pay") }
            else Panel(padding = 0.dp) {
                rows.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(color = C.line)
                    PayLine(s, r, period, today, { editing = r }) {
                        if (r.paidDay == null) onChange(s.withPaid(r.id, today.toEpochDay(), method), tr("Paid {} for {}", rupees(r.amount), r.name))
                        else onChange(s.withUnpaid(r.id), tr("{} is not paid", r.name))
                    }
                }
            }
            if (isNow) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Money came", modifier = Modifier.weight(1f), color = C.good, onClick = onIncome)
                BigButton("Add item", modifier = Modifier.weight(1f)) {
                    val color = (0..5).minByOrNull { c -> rows.count { it.color == c } } ?: 0
                    editing = PayRow(0, 0, s.current.start, "", "bill", color, 0)
                }
            }
        }
    }
    editing?.let { row ->
        PaySheet(s, row, today, { editing = null }, { always ->
            editing = null
            onChange(s.withoutPayRow(row.id, always), if (always && row.paidDay != null) tr("{} will not come next month", row.name) else tr("{} removed", row.name))
        }) { saved, monthly, stays ->
            editing = null
            onChange(s.withPayRow(saved, monthly, stays), tr(if (row.id == 0L) "{} added" else "{} saved", saved.name))
        }
    }
}

@Composable
private fun RowScope.Sum(label: String, amount: String, color: Color) = Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
    T(label, 12.sp, color = C.muted, maxLines = 1)
    T(amount, 16.sp, 800, color, maxLines = 1, tabular = true)
}

@Composable
private fun PayLine(s: BudgetState, r: PayRow, period: Period, today: LocalDate, onEdit: () -> Unit, onToggle: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClickLabel = tr("Edit"), onClick = onEdit).heightIn(min = 64.dp).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    val paid = r.paidDay != null
    val late = !paid && r.month < period.start
    PocketBadge(r.art)
    Column(Modifier.weight(1f)) {
        T(r.name, 16.sp, 600, maxLines = 1)
        T(
            when {
                paid -> tr("Paid") + " · " + dayName(r.paidDay!!, today) + " · " + tr(r.method.label)
                late -> tr("Left from {}", s.monthName(r.month))
                r.planId != 0L -> tr("Every month")
                else -> tr("One time")
            },
            12.sp, if (late) 600 else 400, if (late) C.over else if (paid) C.good else C.muted, maxLines = 1,
        )
    }
    T(rupees(r.amount), 16.sp, 700, tabular = true)
    Box(
        Modifier.size(48.dp).clip(CircleShape).toggleable(paid, role = Role.Checkbox) { onToggle() }.semantics { contentDescription = tr("Paid") + " " + r.name },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).then(if (paid) Modifier.background(GreenBrush, CircleShape) else Modifier.border(2.dp, C.muted.copy(alpha = 0.6f), CircleShape)),
            Alignment.Center,
        ) { if (paid) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = Color.White) }
    }
}

/** Adds or changes one payment. */
@Composable
private fun PaySheet(
    s: BudgetState, start: PayRow, today: LocalDate, onDismiss: () -> Unit, onRemove: (always: Boolean) -> Unit,
    onSave: (row: PayRow, monthly: Boolean, amountStays: Boolean) -> Unit,
) {
    val isNew = start.id == 0L
    val thisMonth = start.month == s.current.start
    val plan = s.payPlans.find { it.id == start.planId }
    var r by remember { mutableStateOf(start) }
    var monthly by remember { mutableStateOf(isNew || plan != null) }
    var stays by remember { mutableStateOf(false) }
    var loanMenu by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    val ok = r.name.isNotBlank() && r.amount > 0
    FormSheet(if (isNew) "Add item" else "Edit item", if (isNew) "Add item" else "Save", ok, onDismiss, { onSave(r.copy(name = r.name.trim()), monthly, stays) }) {
        OutlinedTextField(
            r.name, { r = r.copy(name = it.take(20)) }, Modifier.fillMaxWidth(), label = { T("Name", 13.sp) },
            singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words),
        )
        AmountField(if (r.amount == 0L) "" else r.amount.toString(), { r = r.copy(amount = it.toLongOrNull() ?: 0) }, Modifier.fillMaxWidth(), "Amount")
        IconRow(r.icon, hueOf(r.art)) { r = r.copy(icon = it) }
        Column {
            if (thisMonth) SheetRow(Icons.Rounded.Repeat, "Every month", { monthly = !monthly }) {
                Switch(monthly, { monthly = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.accent, checkedThumbColor = C.onAccent))
            }
            // A new amount is for this month only, unless they say it stays.
            if (thisMonth && monthly && plan != null && r.amount != plan.amount && r.amount > 0) {
                SheetRow(Icons.Rounded.CalendarMonth, tr("{} for next months too", rupees(r.amount)), { stays = !stays }) {
                    Switch(stays, { stays = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.accent, checkedThumbColor = C.onAccent))
                }
            }
            val loans = s.loans.filter { !it.given && (it.left > 0 || it.id == start.loanId) }
            if (loans.isNotEmpty()) SheetRow(Icons.Rounded.AccountBalance, "Part of a loan", { loanMenu = true }) {
                Box {
                    T((loans.find { it.id == r.loanId }?.name ?: tr("None")) + "  ▾", 15.sp, 700, C.accent, maxLines = 1)
                    DropdownMenu(loanMenu, { loanMenu = false }, containerColor = C.card) {
                        DropdownMenuItem(text = { T("None", 15.sp) }, onClick = { r = r.copy(loanId = 0); loanMenu = false })
                        loans.forEach { l -> DropdownMenuItem(text = { T(l.name, 15.sp) }, onClick = { r = r.copy(loanId = l.id); loanMenu = false }) }
                    }
                }
            }
        }
        r.paidDay?.let { day ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                T("Paid", 15.sp, 700, C.good, Modifier.weight(1f))
                SmallChip(dayName(day, today), Icons.Rounded.CalendarMonth, name = "Change date") { pickingDate = true }
                SmallChip(tr(r.method.label), name = "How you paid") { r = r.copy(method = PayMethod.entries[(r.method.ordinal + 1) % PayMethod.entries.size]) }
            }
        }
        if (!isNew) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.ground).padding(14.dp), Arrangement.spacedBy(8.dp)) {
            T(tr("Remove {}", start.name), 15.sp, 700, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (thisMonth && plan != null) {
                    RemoveButton("Only this month") { onRemove(false) }
                    RemoveButton("From now on") { onRemove(true) }
                } else RemoveButton("Remove") { onRemove(false) }
            }
        }
    }
    if (pickingDate) DayPickerDialog(r.paidDay ?: today.toEpochDay(), minOf(r.month, today.toEpochDay()), today.toEpochDay(), { pickingDate = false }) { r = r.copy(paidDay = it) }
}

@Composable
private fun SheetRow(icon: ImageVector, text: String, onClick: () -> Unit, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(22.dp), tint = C.accent)
    T(text, 15.sp, 600, modifier = Modifier.weight(1f), maxLines = 2)
    end()
}

@Composable
private fun RowScope.RemoveButton(text: String, onClick: () -> Unit) = Box(
    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(C.card).border(1.5.dp, C.over, RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
    Alignment.Center,
) { T(text, 14.sp, 700, C.over, align = TextAlign.Center, maxLines = 2) }
