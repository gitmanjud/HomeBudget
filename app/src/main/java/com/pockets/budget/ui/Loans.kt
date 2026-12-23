package com.pockets.budget.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import java.time.LocalDate

@Composable
fun LoansScreen(s: BudgetState, today: LocalDate, onChange: (BudgetState, String) -> Unit) {
    var editing by remember { mutableStateOf<Loan?>(null) }
    var paying by remember { mutableStateOf<Loan?>(null) }
    val (given, taken) = s.loans.partition { it.given }
    Page {
        Title("Loans")
        PrincessCard("We have to pay", taken.sumOf { it.left })
        HubTile(
            tr("Others have to pay us"), given.sumOf { it.left }, Icons.Rounded.AccountBalanceWallet, C.good,
            Brush.linearGradient(listOf(Color(0xFFE3F5E9), Color(0xFFC2EBCF))), Modifier.fillMaxWidth(),
        ) {}
        taken.forEach { LoanCard(it, today, { editing = it }) { paying = it } }
        if (given.isNotEmpty()) {
            Section("Others have to pay us")
            given.forEach { LoanCard(it, today, { editing = it }) { paying = it } }
        }
        OutlinedButton(
            { editing = Loan(0, "", false, 0, start = today.toEpochDay()) }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(18.dp), border = BorderStroke(1.5.dp, C.accent),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = C.accentInk),
        ) {
            Icon(Icons.Rounded.Add, null)
            T("Add a loan", 15.sp, 700, modifier = Modifier.padding(start = 6.dp))
        }
    }
    editing?.let { loan ->
        LoanDialog(loan, { editing = null }, { editing = null; onChange(s.withoutLoan(loan.id), tr("{} removed", loan.name)) }) {
            editing = null
            onChange(s.withLoan(it), tr("{} saved", it.name))
        }
    }
    paying?.let { loan ->
        PayDialog(loan, { paying = null }) {
            paying = null
            onChange(s.withLoanPayment(loan.id, it, today), if (loan.given) tr("Got {} from {}", rupees(it), loan.name) else tr("Paid {} for {}", rupees(it), loan.name))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoanCard(loan: Loan, today: LocalDate, onEdit: () -> Unit, onPay: () -> Unit) = Panel(padding = 0.dp) {
    Column(Modifier.clickable(onClickLabel = "Edit loan", onClick = onEdit).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(loan.name, 17.sp, 800, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 1)
            T(if (loan.left == 0L) "Finished" else tr("{} left", rupees(loan.left)), 15.sp, 700, if (loan.left == 0L) C.accentInk else C.ink, tabular = true)
        }
        Bar(if (loan.total > 0) loan.paid.toFloat() / loan.total else 0f, C.accent, height = 9.dp)
        val ends = loan.endDay?.let { LocalDate.ofEpochDay(it) }
        val overdue = ends != null && ends < today && loan.left > 0
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DateTag(Icons.Rounded.CalendarMonth, tr("Taken {}", fullDay(loan.start)), C.muted, C.ground)
            if (ends != null) DateTag(
                Icons.Rounded.Flag, tr(if (overdue) "Overdue since {}" else "Due {}", fullDay(loan.endDay)),
                if (overdue) C.over else C.accentInk, if (overdue) C.warnSoft else C.accentSoft,
            )
        }
        if (loan.left > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            val due = loan.nextDue(today)
            val late = due != null && due < today
            val text = if (due == null) "" else tr(if (late) "{} was due {}" else "{} due {}", rupees(minOf(loan.monthly, loan.left)), if (due == today) tr("today") else due.format(DayMonth))
            T(text, 14.sp, if (late) 600 else 400, if (late) C.over else C.muted, Modifier.weight(1f))
            PinkButton(if (loan.given) "Got it" else "Pay", onClick = onPay)
        }
    }
}

private fun fullDay(day: Long) = LocalDate.ofEpochDay(day).format(dates("d MMM yyyy"))

@Composable
private fun DateTag(icon: ImageVector, text: String, ink: Color, back: Color) = Row(
    Modifier.background(back, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
    Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(14.dp), tint = ink)
    T(text, 12.sp, 600, ink, maxLines = 1)
}

@Composable
private fun PayDialog(loan: Loan, onDismiss: () -> Unit, onPay: (Long) -> Unit) {
    var amount by remember { mutableStateOf((if (loan.monthly > 0) minOf(loan.monthly, loan.left) else loan.left).toString()) }
    val value = amount.toLongOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card,
        title = { Section(if (loan.given) tr("Money from {}", loan.name) else tr("Pay {}", loan.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(amount, { amount = it }, Modifier.fillMaxWidth(), "Amount", 8)
                T(tr("{} left", rupees(loan.left)), 13.sp, color = if (value > loan.left) C.over else C.muted)
            }
        },
        confirmButton = { TextButton({ onPay(value) }, enabled = value in 1..loan.left) { T(if (loan.given) "Got it" else "Mark as paid", 15.sp, 700) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    )
}

@Composable
private fun LoanDialog(start: Loan, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (Loan) -> Unit) {
    var loan by remember { mutableStateOf(start) }
    var confirmRemove by remember { mutableStateOf(false) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    val today = LocalDate.now().toEpochDay()
    fun show(n: Long) = if (n == 0L) "" else n.toString()
    fun read(t: String) = t.toLongOrNull() ?: 0
    val tooMuch = loan.paid > loan.total
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card,
        title = { Section(if (start.id == 0L) "New loan" else "Edit loan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("We pay", !loan.given) { loan = loan.copy(given = false) }
                    Choice("They pay us", loan.given) { loan = loan.copy(given = true) }
                }
                OutlinedTextField(
                    loan.name, { loan = loan.copy(name = it.take(20)) }, Modifier.fillMaxWidth(),
                    label = { T(if (loan.given) "Person's name" else "Loan name", 13.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp),
                    textStyle = TextStyle(fontSize = 16.sp, color = C.ink), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words),
                )
                AmountField(show(loan.total), { loan = loan.copy(total = read(it)) }, Modifier.fillMaxWidth(), "Total amount", 8)
                AmountField(show(loan.paid), { loan = loan.copy(paid = read(it)) }, Modifier.fillMaxWidth(), "Already paid", 8)
                if (tooMuch) T("This is more than the total amount.", 13.sp, color = C.over)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountField(show(loan.monthly), { loan = loan.copy(monthly = read(it)) }, Modifier.weight(1.5f), "Monthly EMI", 8)
                    OutlinedTextField(
                        "${loan.dueDay ?: ""}",
                        { t ->
                            val n = t.filter { it in '0'..'9' }.take(2).toIntOrNull()
                            if (n == null || n in 1..31) loan = loan.copy(dueDay = n)
                        },
                        Modifier.weight(1f), label = { T("Due day", 13.sp, maxLines = 1) }, singleLine = true, shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(fontSize = 16.sp, color = C.ink), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Taken on", 14.sp, 600, modifier = Modifier.weight(1f))
                    SmallChip(fullDay(loan.start), Icons.Rounded.CalendarMonth, name = "Change date") { pickingStart = true }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Due date", 14.sp, 600, modifier = Modifier.weight(1f))
                    val end = loan.endDay
                    if (end == null) SmallChip(tr("Add"), Icons.Rounded.Add, name = "Add due date") { pickingEnd = true }
                    else {
                        SmallChip(fullDay(end), Icons.Rounded.Flag, name = "Change due date") { pickingEnd = true }
                        IconButton({ loan = loan.copy(endDay = null) }) { Icon(Icons.Rounded.Close, tr("Remove due date"), tint = C.muted) }
                    }
                }
                if (start.id != 0L) TextButton({ if (confirmRemove) onRemove() else confirmRemove = true }, contentPadding = PaddingValues(0.dp)) {
                    T(if (confirmRemove) "Tap again to remove" else "Remove loan", 14.sp, 700, C.over)
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(loan.copy(name = loan.name.trim())) }, enabled = loan.name.isNotBlank() && loan.total > 0 && !tooMuch) { T("Save loan", 15.sp, 700) }
        },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    )
    val farPast = LocalDate.of(1990, 1, 1).toEpochDay()
    if (pickingStart) DayPickerDialog(loan.start, farPast, today, { pickingStart = false }) { d ->
        loan = loan.copy(start = d, endDay = loan.endDay?.takeIf { it >= d })
    }
    if (pickingEnd) DayPickerDialog(loan.endDay ?: (today + 365), loan.start, LocalDate.now().plusYears(40).toEpochDay(), { pickingEnd = false }) { d ->
        loan = loan.copy(endDay = d)
    }
}
