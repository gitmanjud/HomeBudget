package com.pockets.budget.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import java.time.LocalDate
import kotlinx.coroutines.launch

private val FullScreen = setOf("iadd", "iedit", "add", "edit", "pin", "pout", "pedit", "sin", "sout", "sedit", "lin", "ledit")
private val FarPast: Long = LocalDate.of(1990, 1, 1).toEpochDay()

/**
 * Routes are short strings so the back stack survives rotation: home, reminders, history, loans, report, pay, iadd and iedit:ENTRY (money that came),
 * pocket:ID, add:POCKET, edit:ID, savings, box:ID, longterm, project:ID,
 * pin/pout:POCKET and pedit:ENTRY (pocket money), sin/sout:BOX and sedit:ENTRY (savings), lin:PROJECT and ledit:ENTRY (long-term).
 */
@Composable
fun PocketsRoot(model: BudgetViewModel) {
    var stack by rememberSaveable { mutableStateOf(arrayListOf("home")) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val s = model.state
    val today = model.today

    fun open(route: String) { if (stack.last() != route) stack = ArrayList(stack + route) }
    fun tab(route: String) { stack = if (route == "home") arrayListOf("home") else arrayListOf("home", route) }
    fun back() { if (stack.size > 1) stack = ArrayList(stack.dropLast(1)) }
    fun say(text: String, undo: BudgetState? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(tr(text), if (undo != null) tr("Undo") else null, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed && undo != null) model.update(undo)
        }
    }
    fun change(next: BudgetState, text: String) { model.update(next); say(text, undo = s) }

    BackHandler(stack.size > 1) { back() }
    val route = stack.last()
    val fullScreen = route.substringBefore(':') in FullScreen

    Scaffold(
        Modifier.background(PageBrush), containerColor = Color.Transparent, contentColor = C.ink,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!fullScreen) BottomBar(route, ::tab) {
                if (s.pockets.isEmpty()) { tab("home"); say("Add a pocket first") } else open("add:" + route.substringAfter("pocket:", "0"))
            }
        },
    ) { padding ->
        AnimatedContent(
            route, Modifier.padding(padding).consumeWindowInsets(padding),
            transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 24 }) togetherWith fadeOut(tween(120)) }, label = "screen",
        ) { shown ->
            val id = shown.substringAfter(':', "0").toLong()
            when (val kind = shown.substringBefore(':')) {
                "home" -> HomeScreen(s, today, { open("pocket:$it") }, { open("reminders") }, { open("savings") }, { open("longterm") }, { open("settings") }, { say(it) }, { targetId, amount, adding, note ->
                    val day = today.toEpochDay()
                    val pocketId = targetId
                    val loan = s.loans.find { it.id == targetId }
                    val payment = s.payRows.find { it.id == targetId }
                    if (payment != null) change(s.withPaid(payment.id, day, payment.method, amount), tr("Paid {} for {}", rupees(amount), payment.name))
                    else
                    if (loan != null) change(s.withLoanPayment(loan.id, amount, today), if (loan.given) tr("Got {} from {}", rupees(amount), loan.name) else tr("Paid {} for {}", rupees(amount), loan.name))
                    else if (s.boxes.any { it.id == targetId }) change(s.withMoney(MoneyEntry(0, if (adding) amount else -amount, note, day, boxId = targetId)), tr("{} saved", rupees(amount)))
                    else if (s.projects.any { it.id == targetId }) change(s.withMoney(MoneyEntry(0, amount, note, day, projectId = targetId)), tr("{} saved", rupees(amount)))
                    else if (adding) change(s.withMoney(MoneyEntry(0, amount, note, day, pocketId = pocketId)), tr("{} added to {}", rupees(amount), tr(s.pocket(pocketId)?.name ?: "")))
                    else {
                        model.saveExpense(Expense(0, pocketId, amount, note, day, s.expenses.lastOrNull()?.method ?: PayMethod.UPI, null))
                        say(tr("{} saved", rupees(amount)), undo = s)
                    }
                }, { open("pay") }) { change(s.withPlan(s.pockets + it, s.settings, today), tr("{} added", tr(it.name))) }
                "pay" -> PayScreen(s, today, ::back, { open("iadd") }, { open("iedit:$it") }, ::change)
                "iadd", "iedit" -> {
                    val old = if (kind == "iedit") s.income.find { it.id == id } else null
                    MoneyScreen(
                        tr("Money came"), old, true, "", emptyList(), 0, { null }, s.periods.first().start, today.toEpochDay(), today, ::back,
                        onSave = { amount, note, day, _ -> change(s.withIncome(MoneyEntry(old?.id ?: 0, amount, note, day)), "Saved"); back() },
                        onDelete = { change(s.withoutIncome(id), "Deleted"); back() }, onMessage = { say(it) }, noteLabel = "From where?",
                    )
                }
                "settings" -> SettingsScreen(s, ::back, { say(it) }) { model.update(s.withPlan(s.pockets, it, today)) }
                "history" -> HistoryScreen(s, today, { line ->
                    when (line.kind) {
                        LineKind.EXPENSE -> open("edit:${line.id}")
                        LineKind.POCKET -> open("pedit:${line.id}")
                        LineKind.LONG_TERM -> open("ledit:${line.id}")
                        LineKind.SAVING -> open("sedit:${line.id}")
                        // Loans and moves are handled in History; the To pay list has its own history.
                        LineKind.LOAN, LineKind.MOVE, LineKind.INCOME, LineKind.PAY -> {}
                    }
                }, ::change)
                "reminders" -> RemindersScreen(s, today, ::back, { say(it) }, ::change)
                "loans" -> LoansScreen(s, today, ::change)
                "report" -> ReportScreen(s) { shareReport(context, it) }
                "savings" -> SavingsScreen(s, ::back, { open("box:$it") }, ::change)
                "box" -> BoxScreen(s, today, id, ::back, { adding -> open((if (adding) "sin:" else "sout:") + id) }, { open("sedit:$it") }, ::change)
                "longterm" -> LongTermScreen(s, today, ::back, { open("project:$it") }, ::change)
                "project" -> ProjectScreen(s, today, id, ::back, { open("lin:$id") }, { open("ledit:$it") }, ::change)
                "pocket" -> {
                    if (s.pockets.none { it.id == id }) LaunchedEffect(Unit) { tab("home") }
                    PocketScreen(
                        s, today, id, ::back, { open("edit:$it") },
                        { p -> change(s.withPlan(s.pockets.map { if (it.id == p.id) p else it }, s.settings, today), tr("{} saved", tr(p.name))) },
                        { change(s.withPlan(s.pockets.filterNot { it.id == id }, s.settings, today), tr("{} removed", tr(s.pocket(id)?.name ?: ""))) },
                        { from, amount ->
                            model.update(s.withTransfer(from, id, amount, today))
                            say(tr("Moved {} into {}", rupees(amount), tr(s.pocket(id)?.name ?: "")), undo = s)
                        },
                        { adding -> open((if (adding) "pin:" else "pout:") + id) }, { open("pedit:$it") },
                    )
                }
                "pin", "pout", "pedit" -> {
                    val old = if (kind == "pedit") s.extras.find { it.id == id } else null
                    val pocketId = old?.pocketId ?: id
                    MoneyScreen(
                        tr(s.pocket(pocketId)?.name ?: ""), old, kind != "pout", "Take out", emptyList(), 0, { null },
                        s.periods.first().start, s.current.end, today, ::back,
                        onSave = { amount, note, day, _ ->
                            change(s.withMoney(MoneyEntry(old?.id ?: 0, amount, note, day, pocketId = pocketId)), "Saved")
                            back()
                        },
                        onDelete = { change(s.withoutMoney(id), "Deleted"); back() }, onMessage = { say(it) },
                    )
                }
                "sin", "sout", "sedit" -> {
                    val old = if (kind == "sedit") s.saved.find { it.id == id } else null
                    val totals = s.boxTotals()
                    MoneyScreen(
                        tr("Savings"), old, kind != "sout", "Withdraw", s.boxes, old?.boxId ?: id.takeIf { b -> s.boxes.any { it.id == b } } ?: s.boxes.firstOrNull()?.id ?: 0,
                        { box -> (totals[box] ?: 0) - (if (old?.boxId == box) old.amount else 0) },
                        FarPast, today.toEpochDay(), today, ::back,
                        onSave = { amount, note, day, box ->
                            change(s.withMoney(MoneyEntry(old?.id ?: 0, amount, note, day, boxId = box)), "Saved")
                            back()
                        },
                        onDelete = { change(s.withoutMoney(id), "Deleted"); back() }, onMessage = { say(it) },
                    )
                }
                "lin", "ledit" -> {
                    val old = if (kind == "ledit") s.projectSpends.find { it.id == id } else null
                    MoneyScreen(
                        tr("Long-term"), old, true, "", s.projects, old?.projectId ?: id, { null },
                        FarPast, today.toEpochDay(), today, ::back,
                        onSave = { amount, note, day, project ->
                            change(s.withMoney(MoneyEntry(old?.id ?: 0, amount, note, day, projectId = project)), "Saved")
                            back()
                        },
                        onDelete = { change(s.withoutMoney(id), "Deleted"); back() }, onMessage = { say(it) },
                        spendOnly = true, noteLabel = "What was it for?",
                    )
                }
                else -> {
                    val editing = shown.startsWith("edit")
                    AddScreen(s, today, if (editing) id else 0, if (editing) 0 else id, ::back, onSave = {
                        model.saveExpense(it)
                        back()
                        say(tr("{} saved", rupees(it.amount)), undo = s)
                    }, onDelete = {
                        model.update(s.withoutExpense(it))
                        back()
                        say("Expense deleted", undo = s)
                    }, onMessage = { say(it) })
                }
            }
        }
    }
}

@Composable
private fun BottomBar(route: String, onTab: (String) -> Unit, onAdd: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val shape = RoundedCornerShape(32.dp)
        Row(
            Modifier.padding(top = 26.dp).fillMaxWidth().height(64.dp).soft(shape, 10.dp).clip(shape).background(C.card).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab("Home", Icons.Rounded.Home, route.substringBefore(':') in setOf("home", "pay", "reminders", "pocket", "savings", "box", "longterm", "project", "settings")) { onTab("home") }
            Tab("History", Icons.AutoMirrored.Rounded.ReceiptLong, route == "history") { onTab("history") }
            Spacer(Modifier.weight(1f))
            Tab("Loans", Icons.Rounded.AccountBalance, route == "loans") { onTab("loans") }
            Tab("Report", Icons.Rounded.BarChart, route == "report") { onTab("report") }
        }
        Box(
            Modifier.size(66.dp).soft(CircleShape, 10.dp).background(Color.White, CircleShape).padding(4.dp).clip(CircleShape).background(AccentBrush)
                .clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = tr("Add expense") },
            Alignment.Center,
        ) { Icon(Icons.Rounded.Add, null, Modifier.size(32.dp), tint = Color.White) }
    }
}

@Composable
private fun RowScope.Tab(name: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.weight(1f).fillMaxHeight().selectable(on, role = Role.Tab, onClick = onClick).semantics { contentDescription = tr(name) }, Alignment.Center) {
        Box(Modifier.size(46.dp).background(if (on) C.accentSoft else Color.Transparent, CircleShape), Alignment.Center) {
            Icon(icon, null, Modifier.size(25.dp), tint = if (on) C.accent else C.muted.copy(alpha = 0.7f))
        }
    }
}

/** Opens WhatsApp directly, or the normal share sheet when it isn't installed. */
private fun shareReport(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent(send).setPackage("com.whatsapp"))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(send, "Share report"))
    }
}
