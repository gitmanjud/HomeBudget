package com.pockets.budget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import com.pockets.budget.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Getters, so dates follow the chosen language.
private val MonthYear get() = dates("MMMM yyyy")
private val Month get() = dates("MMMM")
val DayMonth: DateTimeFormatter get() = dates("d MMM")
private val Weekday get() = dates("EEE")

fun dayName(day: Long, today: LocalDate): String {
    val date = LocalDate.ofEpochDay(day)
    return when (daysBetween(day, today)) {
        0L -> tr("Today")
        1L -> tr("Yesterday")
        else -> if (date.year == today.year) date.format(DayMonth) else date.format(dates("d MMM yyyy"))
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
    Arrangement.spacedBy(16.dp), content = content,
)

/** A four-pointed twinkle. */
private fun DrawScope.sparkle(x: Float, y: Float, r: Float) {
    val t = r * 0.22f
    drawPath(Path().apply {
        moveTo(x, y - r); lineTo(x + t, y - t); lineTo(x + r, y); lineTo(x + t, y + t)
        lineTo(x, y + r); lineTo(x - t, y + t); lineTo(x - r, y); lineTo(x - t, y - t); close()
    }, Color.White.copy(alpha = 0.85f))
}

/** The coloured card with the princess. [bar] shows how much is left, 0 to 1. */
@Composable
fun PrincessCard(label: String, amount: Long, bar: Float? = null) {
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 150.dp).soft(shape, 12.dp).clip(shape).background(HeroBrush)
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.13f), size.height * 0.55f, Offset(size.width * 0.85f, 0f))
                drawCircle(Color.White.copy(alpha = 0.1f), size.height * 0.3f, Offset(0f, size.height))
                sparkle(size.width * 0.5f, size.height * 0.16f, 7.dp.toPx())
                sparkle(size.width * 0.58f, size.height * 0.34f, 4.dp.toPx())
            },
    ) {
        Image(
            painterResource(R.drawable.art_girl), null,
            Modifier.align(Alignment.BottomEnd).padding(end = 6.dp).offset(y = 10.dp).size(118.dp, 140.dp),
        )
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(start = 24.dp, end = 128.dp, top = 20.dp, bottom = 20.dp)) {
            T(label, 15.sp, 500, Color.White)
            val length = rupees(amount).length
            T(countUp(amount), if (length > 10) 23.sp else if (length > 8) 28.sp else 36.sp, 800, Color.White, maxLines = 1, tabular = true)
            if (bar != null) { Spacer(Modifier.height(12.dp)); Bar(bar, Color.White, Color.White.copy(alpha = 0.3f), 10.dp) }
        }
    }
}

// ---------- Home ----------

@Composable
fun HomeScreen(
    s: BudgetState, today: LocalDate, onPocket: (Long) -> Unit, onReminders: () -> Unit,
    onSavings: () -> Unit, onLongTerm: () -> Unit, onSettings: () -> Unit,
    onMessage: (String) -> Unit, onVoice: (targetId: Long, amount: Long, adding: Boolean, note: String) -> Unit,
    onPay: () -> Unit, onNewPocket: (Pocket) -> Unit,
) {
    var newPocket by remember { mutableStateOf<Pocket?>(null) }
    var heard by remember { mutableStateOf<List<String>?>(null) }
    val listen = rememberVoice(onMessage) { heard = it }
    val hint = "Say: Groceries 450 vegetables"
    val all = s.statuses()
    val available = all.sumOf { it.available }
    val left = all.sumOf { it.left }
    val days = s.daysLeft(today)
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("${s.current.labelDate.format(Month)} · " + tr(if (days == 1) "{} day left" else "{} days left", days), 14.sp, color = C.muted)
                Title("Home Budget")
            }
            Box(Modifier.soft(CircleShape, 6.dp)) { MicButton(42.dp, "Speak") { if (s.voiceTargets().isEmpty()) onMessage("Add a pocket first") else listen(hint) } }
            Spacer(Modifier.width(10.dp))
            CircleButton(Icons.Rounded.Notifications, "Reminders", tint = C.accent, onClick = onReminders)
            Spacer(Modifier.width(10.dp))
            CircleButton(Icons.Rounded.Settings, "Settings", tint = C.accent, onClick = onSettings)
        }
        PrincessCard(if (left < 0) "Over budget" else "Money left", left, if (available > 0) left.toFloat() / available else 0f)
        PayCard(s, onPay)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SavingsTile(s, Modifier.weight(1f), onSavings)
            LongTermTile(s, Modifier.weight(1f), onLongTerm)
        }
        all.filter { it.usedPercent >= 80 && it.spent > 0 }.maxByOrNull { it.used }?.takeIf { s.settings.warn }?.let {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.warnSoft).clickable { onPocket(it.pocket.id) }.padding(14.dp, 12.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Warning, null, Modifier.size(20.dp), tint = C.warnInk)
                T(tr(if (it.left < 0) "{} is over budget" else "{} is almost finished", tr(it.pocket.name)), 14.sp, 600, C.warnInk)
            }
        }
        s.reminders.filter { it.isNear(today) }.sortedBy { it.day }.forEach {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.accentSoft).clickable(onClick = onReminders).padding(14.dp, 12.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Notifications, null, Modifier.size(20.dp), tint = C.accentInk)
                T("${it.name}: ${tr(it.whenText(today))}", 14.sp, 600, C.accentInk)
            }
        }
        (all + listOf<PocketStatus?>(null)).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { st ->
                    val shape = RoundedCornerShape(26.dp)
                    Column(
                        Modifier.weight(1f).then(if (st != null) Modifier.soft(shape, 5.dp) else Modifier).clip(shape)
                            .background(if (st != null) C.card else Color.Transparent)
                            .clickable { if (st != null) onPocket(st.pocket.id) else newPocket = newOne(s.pockets, "bill").copy(leftover = Leftover.CARRY) }.padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (st != null) {
                            PocketRound(st.pocket, 1f - st.used, 100.dp)
                            T(st.pocket.name, 14.sp, 500, C.muted, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                            T(countUp(st.left), 20.sp, 800, if (st.left < 0) C.over else hueOf(st.pocket).ink, maxLines = 1, tabular = true)
                        } else {
                            AddRound(100.dp)
                            T("Pocket", 14.sp, 600, C.accent, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    newPocket?.let { start ->
        PocketDialog(start, isNew = true, canRemove = false, hasSpending = false, onDismiss = { newPocket = null }, onRemove = {}, boxes = s.boxes) {
            newPocket = null
            onNewPocket(it)
        }
    }
    heard?.let { list ->
        VoiceSheet(list, s, { listen(hint) }, { heard = null }) { id, amount, adding, note -> heard = null; onVoice(id, amount, adding, note) }
    }
}

@Composable
fun AddRound(diameter: Dp = 118.dp) {
    val line = C.accent.copy(alpha = 0.5f)
    Box(
        Modifier.size(diameter).drawBehind {
            drawCircle(
                line, size.minDimension / 2 - 5.dp.toPx(),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx()))),
            )
        },
        Alignment.Center,
    ) { Icon(Icons.Rounded.Add, null, Modifier.size(44.dp), tint = C.accent) }
}

// ---------- Lists ----------

@Composable
private fun RowLine() = HorizontalDivider(color = C.line)

@Composable
fun EntryRow(
    title: String, detail: String, amount: String, pocket: Pocket? = null,
    amountColor: Color = Color.Unspecified, sign: Int = 0, onClick: (() -> Unit)? = null,
) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClickLabel = "Edit", onClick = onClick) else Modifier)
        .heightIn(min = 60.dp).padding(16.dp, 10.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    if (pocket != null) PocketBadge(pocket)
    else if (sign != 0) Box(
        Modifier.size(36.dp).background(if (sign > 0) C.goodSoft else C.accentSoft, RoundedCornerShape(12.dp)), Alignment.Center,
    ) { T(if (sign > 0) "+" else "−", 19.sp, 800, if (sign > 0) C.good else C.accentInk) }
    Column(Modifier.weight(1f)) {
        T(title, 15.sp, 600, maxLines = 1)
        T(detail, 12.sp, color = C.muted, maxLines = 1)
    }
    T(amount, 15.sp, 700, amountColor, tabular = true)
}

@Composable
fun PeriodPicker(s: BudgetState, index: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SoftButton(s.periods[index].labelDate.format(Month) + "  ▾") { open = true }
        DropdownMenu(open, { open = false }, containerColor = C.card) {
            s.periods.indices.reversed().forEach { i ->
                DropdownMenuItem(
                    text = { T(s.periods[i].labelDate.format(MonthYear), 15.sp, if (i == index) 700 else 400) },
                    onClick = { onPick(i); open = false },
                )
            }
        }
    }
}

@Composable
fun HistoryScreen(s: BudgetState, today: LocalDate, onOpen: (MoneyLine) -> Unit, onChange: (BudgetState, String) -> Unit) {
    var index by rememberSaveable(s.periods.size) { mutableIntStateOf(s.periods.lastIndex) }
    var side by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableLongStateOf(0L) }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MoneyLine?>(null) }
    val period = s.periods[index]
    val pocket = filter.takeIf { it in period.budgets }
    val all = s.moneyLines(period).filter { pocket == null || pocket in it.pockets }
    val list = all.filter { side == 0 || (if (side == 1) it.amount > 0 else it.amount < 0) }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("History", Modifier.weight(1f))
            PeriodPicker(s, index) { index = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InOutTile("Money in", all.moneyIn, C.good, C.goodSoft)
            InOutTile("Money out", all.moneyOut, C.accentInk, C.accentSoft)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            listOf("All", "In", "Out").forEachIndexed { i, name -> Choice(name, side == i) { side = i } }
            Box {
                Choice(tr(pocket?.let { s.pocket(it)?.name } ?: "All pockets") + "  ▾", pocket != null) { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = C.card) {
                    DropdownMenuItem(text = { T("All pockets", 15.sp) }, onClick = { filter = 0; menu = false })
                    s.statuses(period).forEach { st ->
                        DropdownMenuItem(text = { T(st.pocket.name, 15.sp) }, onClick = { filter = st.pocket.id; menu = false })
                    }
                }
            }
        }
        if (list.isEmpty()) Panel(padding = 24.dp) { Section("Nothing here yet") }
        list.groupBy { it.day }.forEach { (day, items) ->
            T(dayName(day, today), 14.sp, 600, C.muted)
            Panel(padding = 0.dp) {
                items.forEachIndexed { i, line ->
                    if (i > 0) RowLine()
                    EntryRow(
                        line.title, line.detail, if (line.kind == LineKind.MOVE) rupees(line.moved) else signed(line.amount), line.art,
                        amountColor = if (line.amount > 0) C.good else if (line.amount < 0) C.ink else C.muted,
                    ) { if (line.kind == LineKind.MOVE || line.kind == LineKind.LOAN) deleting = line else onOpen(line) }
                }
            }
        }
    }
    deleting?.let { line ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = C.card,
            title = { Section(tr("Delete {}?", line.title)) },
            text = { T(rupees(if (line.kind == LineKind.MOVE) line.moved else kotlin.math.abs(line.amount)) + " · " + dayName(line.day, today), 15.sp, color = C.muted) },
            confirmButton = { TextButton({ deleting = null; onChange(s.withoutLine(line), "Deleted") }) { T("Delete", 15.sp, 700, C.over) } },
            dismissButton = { TextButton({ deleting = null }) { T("Cancel", 15.sp, 600) } },
        )
    }
}

@Composable
private fun RowScope.InOutTile(label: String, amount: Long, ink: Color, back: Color) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(back).padding(16.dp, 12.dp),
) {
    T(label, 13.sp, 500, ink, maxLines = 1)
    T(countUp(amount), 20.sp, 800, ink, maxLines = 1, tabular = true)
}

// ---------- One pocket ----------

@Composable
fun PocketScreen(
    s: BudgetState, today: LocalDate, id: Long,
    onBack: () -> Unit, onEdit: (Long) -> Unit, onSave: (Pocket) -> Unit, onRemove: () -> Unit, onMove: (from: Long, amount: Long) -> Unit,
    onMoney: (adding: Boolean) -> Unit, onEditMoney: (Long) -> Unit,
) {
    val st = s.statuses().find { it.pocket.id == id } ?: return
    var moving by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val hue = hueOf(st.pocket)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ColorHeader(hue.brush()) {
            TopBar(st.pocket.name, onHeader = true, onBack = onBack) {
                Box {
                    CircleButton(Icons.Rounded.Edit, "More", onHeader = true) { menu = true }
                    DropdownMenu(menu, { menu = false }, containerColor = C.card) {
                        if (s.pockets.size > 1) DropdownMenuItem(
                            text = { T("Move money in", 15.sp) }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null, tint = C.accent) },
                            onClick = { menu = false; moving = true },
                        )
                        DropdownMenuItem(
                            text = { T("Edit pocket", 15.sp) }, leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = C.accent) },
                            onClick = { menu = false; editing = true },
                        )
                    }
                }
            }
            Row(
                Modifier.padding(start = 24.dp, end = 20.dp, top = 6.dp, bottom = 26.dp),
                Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
            ) {
                HeaderRing(st.pocket, 1f - st.used)
                Column {
                    T(if (st.left < 0) "Over" else "Left", 14.sp, 500, Color.White.copy(alpha = 0.9f))
                    T(countUp(if (st.left < 0) -st.left else st.left), 34.sp, 800, Color.White, maxLines = 1, tabular = true)
                    T(tr("of {}", rupees(st.available)), 13.sp, color = Color.White.copy(alpha = 0.9f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().offset(y = (-38).dp), Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)) {
            RoundAction(Icons.Rounded.Add, tr("Add"), GreenBrush, C.good) { onMoney(true) }
            RoundAction(Icons.Rounded.Remove, tr("Take out"), AccentBrush, C.accent) { onMoney(false) }
        }
        // Newest first: expenses, transfers and money added or taken out by hand.
        fun dayOf(row: Any) = when (row) { is Expense -> row.day; is Transfer -> row.day; else -> (row as MoneyEntry).day }
        fun idOf(row: Any) = when (row) { is Expense -> row.id; is Transfer -> row.id; else -> (row as MoneyEntry).id }
        val rows: List<Any> = (s.expensesIn(s.current, id) + s.transfers.filter { it.day in s.current && (it.to == id || it.from == id) } +
            s.extrasIn(s.current, id))
            .sortedWith(compareByDescending<Any> { dayOf(it) }.thenByDescending { idOf(it) })
        Panel(Modifier.offset(y = (-22).dp).padding(horizontal = 20.dp), padding = 0.dp) {
            rows.forEach { row ->
                if (row is MoneyEntry) {
                    EntryRow(
                        row.note.ifBlank { tr(if (row.amount > 0) "Money added" else "Money taken out") }, dayName(row.day, today),
                        signed(row.amount).replace("-", "−"), amountColor = if (row.amount > 0) C.good else C.accentInk, sign = if (row.amount > 0) 1 else -1,
                    ) { onEditMoney(row.id) }
                } else if (row is Expense) {
                    EntryRow(row.note.ifBlank { st.pocket.name }, dayName(row.day, today), "−" + rupees(row.amount), sign = -1) { onEdit(row.id) }
                } else if (row is Transfer) {
                    val incoming = row.to == id
                    val other = s.pocket(if (incoming) row.from else row.to)?.name
                    EntryRow(
                        tr(if (incoming) "From {}" else "To {}", tr(other ?: "")), dayName(row.day, today),
                        (if (incoming) "+" else "−") + rupees(row.amount), amountColor = if (incoming) C.good else Color.Unspecified, sign = if (incoming) 1 else -1,
                    )
                }
                RowLine()
            }
            val carried = s.carriedInto(s.current, id)
            if (carried > 0) {
                EntryRow("From last month", dayName(s.current.start, today), "+${rupees(carried)}", amountColor = C.good, sign = 1)
                RowLine()
            }
            EntryRow("Budget", dayName(s.current.start, today), "+${rupees(s.current.budgets[id] ?: 0)}", amountColor = C.good, sign = 1)
        }
        Spacer(Modifier.height(8.dp))
    }
    if (editing) PocketDialog(
        st.pocket, isNew = false, canRemove = true, hasSpending = st.spent > 0,
        onDismiss = { editing = false }, onRemove = { editing = false; onRemove() }, rule = s.settings.leftover, boxes = s.boxes,
    ) { editing = false; onSave(it) }
    if (moving) MoveDialog(s, id, { moving = false }) { from, amount -> moving = false; onMove(from, amount) }
}

@Composable
private fun MoveDialog(s: BudgetState, to: Long, onDismiss: () -> Unit, onMove: (Long, Long) -> Unit) {
    val sources = s.statuses().filter { it.pocket.id != to }
    var from by rememberSaveable { mutableLongStateOf(sources.maxBy { it.left }.pocket.id) }
    var amount by rememberSaveable { mutableStateOf("") }
    val max = sources.first { it.pocket.id == from }.left.coerceAtLeast(0)
    val value = amount.toLongOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card,
        title = { Section(tr("Move money into {}", tr(s.pocket(to)?.name ?: ""))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T("Take it from", color = C.muted)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    sources.forEach { Choice(it.pocket.name, it.pocket.id == from) { from = it.pocket.id } }
                }
                AmountField(amount, { amount = it }, Modifier.fillMaxWidth(), "Amount")
                T(tr(if (value > max) "Only {} is left there" else "{} left there", rupees(max)), 13.sp, color = if (value > max) C.over else C.muted)
            }
        },
        confirmButton = { TextButton({ onMove(from, value) }, enabled = value in 1..max) { T("Move money", 15.sp, 700) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", 15.sp, 600) } },
    )
}

// ---------- Report ----------

private fun reportText(s: BudgetState, period: Period): String = buildString {
    val lines = s.moneyLines(period)
    appendLine("*${tr("Home Budget")}: ${period.labelDate.format(MonthYear)}*")
    appendLine("${tr("Money in")}: ${rupees(lines.moneyIn)}")
    appendLine("${tr("Money out")}: ${rupees(lines.moneyOut)}")
    appendLine("${tr("Money left")}: ${rupees(s.statuses(period).sumOf { it.left })}")
    val places = lines.spentByPlace()
    if (places.isNotEmpty()) appendLine()
    places.forEach { (place, amount) -> appendLine("${tr(place.name)}: ${rupees(amount)}") }
}.trim()

@Composable
fun ReportScreen(s: BudgetState, onShare: (String) -> Unit) {
    var index by rememberSaveable(s.periods.size) { mutableIntStateOf(s.periods.lastIndex) }
    val period = s.periods[index]
    val lines = s.moneyLines(period)
    val came = lines.moneyIn
    val went = lines.moneyOut
    val places = lines.spentByPlace()
    // The same money left in pockets that Home shows.
    val left = s.statuses(period).sumOf { it.left }
    val top = maxOf(came, went, 1)
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("Report", Modifier.weight(1f))
            PeriodPicker(s, index) { index = it }
        }
        Panel(padding = 20.dp) {
            T(if (left < 0) "Over budget" else "Money left", 14.sp, color = C.muted)
            T(countUp(left), 36.sp, 800, if (left < 0) C.over else C.ink, maxLines = 1, tabular = true)
            Spacer(Modifier.height(12.dp))
            BarRow("Money in", came, came.toFloat() / top, C.good, C.good)
            Spacer(Modifier.height(12.dp))
            BarRow("Money out", went, went.toFloat() / top, C.accent, C.accentInk)
        }
        if (places.isNotEmpty()) {
            Section("Where it went")
            Panel(padding = 18.dp) {
                places.forEachIndexed { i, (place, amount) ->
                    if (i > 0) Spacer(Modifier.height(14.dp))
                    BarRow(place.name, amount, amount.toFloat() / places.first().second, hueOf(place).solid, C.ink)
                }
            }
        }
        if (s.savings > 0) Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Saved so far", 15.sp, 600, modifier = Modifier.weight(1f))
                T(rupees(s.savings), 18.sp, 800, C.accentInk, tabular = true)
            }
        }
        PinkButton("Share on WhatsApp", Modifier.fillMaxWidth()) { onShare(reportText(s, period)) }
    }
}

/** A name and amount over a bar. */
@Composable
private fun BarRow(name: String, amount: Long, share: Float, color: Color, ink: Color) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        T(name, 15.sp, 600, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 1)
        T(rupees(amount), 16.sp, 800, ink, tabular = true)
    }
    Bar(share, color, height = 9.dp)
}
