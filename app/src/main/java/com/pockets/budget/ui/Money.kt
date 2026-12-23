package com.pockets.budget.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.*
import java.time.LocalDate

// ---------- Tiles on Home ----------

/** A small coloured tile on Home that opens Savings or Long-term. */
@Composable
fun HubTile(label: String, amount: Long, icon: ImageVector, ink: Color, brush: Brush, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.soft(shape, 5.dp, ink).clip(shape).background(brush).clickable(onClick = onClick).padding(12.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(icon, null, Modifier.size(26.dp), tint = ink) }
        Column(Modifier.weight(1f)) {
            T(label, 12.sp, 500, ink.copy(alpha = 0.8f), maxLines = 1)
            T(countUp(amount), 17.sp, 800, ink, maxLines = 1, tabular = true)
        }
    }
}

@Composable
fun SavingsTile(s: BudgetState, modifier: Modifier, onClick: () -> Unit) = HubTile(
    tr("Savings"), s.savings, Icons.Rounded.Savings, C.accentInk,
    Brush.linearGradient(listOf(C.accentSoft, lerp(C.accentSoft, C.accent, 0.15f))), modifier, onClick,
)

@Composable
fun LongTermTile(s: BudgetState, modifier: Modifier, onClick: () -> Unit) = HubTile(
    tr("Long-term"), s.longTermSpent, Icons.Rounded.Agriculture, C.good,
    Brush.linearGradient(listOf(Color(0xFFE3F5E9), Color(0xFFC2EBCF))), modifier, onClick,
)

// ---------- Shared pieces ----------

@Composable
private fun RoundGrid(items: List<Pocket>, amountOf: (Long) -> Long, addLabel: String, onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    (items + listOf<Pocket?>(null)).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { p ->
                val shape = RoundedCornerShape(26.dp)
                Column(
                    Modifier.weight(1f).then(if (p != null) Modifier.soft(shape, 5.dp) else Modifier).clip(shape)
                        .background(if (p != null) C.card else Color.Transparent)
                        .clickable { if (p != null) onOpen(p.id) else onAdd() }.padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (p != null) {
                        PocketRound(p, 1f, 100.dp)
                        T(p.name, 14.sp, 500, C.muted, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                        T(countUp(amountOf(p.id)), 20.sp, 800, hueOf(p).ink, maxLines = 1, tabular = true)
                    } else {
                        AddRound(100.dp)
                        T(addLabel, 14.sp, 600, C.accent, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** The coloured top for one box or section: name, picture and total. */
@Composable
private fun BigHeader(p: Pocket, total: Long, under: String?, onBack: () -> Unit, onEdit: () -> Unit) {
    ColorHeader(hueOf(p).brush()) {
        TopBar(p.name, onHeader = true, onBack = onBack) { CircleButton(Icons.Rounded.Edit, "Edit", onHeader = true, onClick = onEdit) }
        Row(
            Modifier.padding(start = 24.dp, end = 20.dp, top = 6.dp, bottom = 26.dp),
            Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
        ) {
            HeaderRing(p, 1f, 96.dp)
            Column {
                T(countUp(total), 32.sp, 800, Color.White, maxLines = 1, tabular = true)
                if (under != null) T(under, 14.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
            }
        }
    }
}

fun newOne(list: List<Pocket>, icon: String) =
    Pocket((list.minOfOrNull { it.id } ?: 0).coerceAtMost(0) - 1, "", icon, (0..5).firstOrNull { c -> list.none { it.color == c } } ?: (list.size % 6), 0)

// ---------- Savings ----------

@Composable
fun SavingsScreen(s: BudgetState, onBack: () -> Unit, onBox: (Long) -> Unit, onChange: (BudgetState, String) -> Unit) {
    var adding by remember { mutableStateOf<Pocket?>(null) }
    val totals = s.boxTotals()
    Column {
        TopBar("Savings", onBack = onBack)
        Page {
            PrincessCard(tr("Total saved"), s.savings)
            RoundGrid(s.boxes, { totals[it] ?: 0 }, tr("Add"), onBox) { adding = newOne(s.boxes, "piggy") }
        }
    }
    adding?.let { start ->
        PocketDialog(start, isNew = true, canRemove = false, hasSpending = false, onDismiss = { adding = null }, onRemove = {}, kind = "saving") {
            adding = null
            onChange(s.withBox(it), tr("{} added", it.name))
        }
    }
}

@Composable
fun BoxScreen(
    s: BudgetState, today: LocalDate, id: Long, onBack: () -> Unit,
    onAdd: (Boolean) -> Unit, onEdit: (Long) -> Unit, onChange: (BudgetState, String) -> Unit,
) {
    val box = s.boxes.find { it.id == id }
    if (box == null) { LaunchedEffect(Unit) { onBack() }; return }
    var editing by remember { mutableStateOf(false) }
    val lines = s.savingLines().filter { it.boxId == id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BigHeader(box, lines.sumOf { it.amount }, null, onBack) { editing = true }
        Row(Modifier.fillMaxWidth().offset(y = (-38).dp), Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)) {
            RoundAction(Icons.Rounded.Add, tr("Add"), GreenBrush, C.good) { onAdd(true) }
            RoundAction(Icons.Rounded.Remove, tr("Withdraw"), AccentBrush, C.accent) { onAdd(false) }
        }
        Column(Modifier.offset(y = (-26).dp).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            lines.groupBy { it.date().withDayOfMonth(1) }.forEach { (month, items) ->
                T(month.format(dates("MMMM yyyy")), 14.sp, 700, C.muted, Modifier.padding(top = 6.dp))
                Panel(padding = 0.dp) {
                    items.forEachIndexed { i, l ->
                        if (i > 0) HorizontalDivider(color = C.line)
                        EntryRow(
                            l.note.ifBlank { tr(if (l.amount > 0) "Added" else "Withdrawn") }, dayName(l.day, today), signed(l.amount).replace("-", "−"),
                            amountColor = if (l.amount > 0) C.good else C.accentInk, sign = if (l.amount > 0) 1 else -1,
                            onClick = if (l.auto) null else ({ onEdit(l.id) }),
                        )
                    }
                }
            }
        }
    }
    if (editing) PocketDialog(box, isNew = false, canRemove = true, hasSpending = false, onDismiss = { editing = false }, onRemove = {
        editing = false; onChange(s.withoutBox(id), tr("{} removed", box.name))
    }, kind = "saving") { editing = false; onChange(s.withBox(it), tr("{} saved", it.name)) }
}

private fun SavingLine.date(): LocalDate = LocalDate.ofEpochDay(day)

fun signed(n: Long) = (if (n > 0) "+" else "") + rupees(n)

// ---------- Long-term ----------

@Composable
fun LongTermScreen(s: BudgetState, today: LocalDate, onBack: () -> Unit, onProject: (Long) -> Unit, onChange: (BudgetState, String) -> Unit) {
    var adding by remember { mutableStateOf<Pocket?>(null) }
    val first = s.projectSpends.minOfOrNull { it.day }
    Column {
        TopBar("Long-term", onBack = onBack)
        Page {
            PrincessCard(tr("Spent in total"), s.longTermSpent)
            s.projects.forEach { p ->
                val spends = s.projectSpends.filter { it.projectId == p.id }
                val since = spends.minOfOrNull { it.day }?.let { LocalDate.ofEpochDay(it).year }
                Panel(padding = 0.dp) {
                    Row(
                        Modifier.clickable { onProject(p.id) }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        PocketBadge(p, 52.dp)
                        Column(Modifier.weight(1f)) {
                            T(p.name, 17.sp, 700, maxLines = 1)
                            if (since != null) T(tr("since {}", since), 12.sp, color = C.muted, maxLines = 1)
                        }
                        T(rupees(spends.sumOf { it.amount }), 18.sp, 800, hueOf(p).ink, tabular = true)
                    }
                }
            }
            val dash = C.accent.copy(alpha = 0.5f)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(22.dp))
                    .drawBehind {
                        drawRoundRect(
                            dash, cornerRadius = CornerRadius(22.dp.toPx()),
                            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
                        )
                    }
                    .clickable { adding = newOne(s.projects, "school") },
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Add, null, tint = C.accent)
                T("Add a section", 15.sp, 700, C.accent, Modifier.padding(start = 6.dp), maxLines = 1)
            }
        }
    }
    adding?.let { start ->
        PocketDialog(start, isNew = true, canRemove = false, hasSpending = false, onDismiss = { adding = null }, onRemove = {}, kind = "section") {
            adding = null
            onChange(s.withProject(it), tr("{} added", it.name))
        }
    }
}

@Composable
fun ProjectScreen(
    s: BudgetState, today: LocalDate, id: Long, onBack: () -> Unit,
    onAdd: () -> Unit, onEdit: (Long) -> Unit, onChange: (BudgetState, String) -> Unit,
) {
    val p = s.projects.find { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    var editing by remember { mutableStateOf(false) }
    val spends = s.projectSpends.filter { it.projectId == id }.sortedWith(compareByDescending<MoneyEntry> { it.day }.thenByDescending { it.id })
    val byYear = spends.groupBy { it.date.year }
    val hue = hueOf(p)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BigHeader(p, spends.sumOf { it.amount }, spends.lastOrNull()?.let { tr("since {}", it.date.year) }, onBack) { editing = true }
        Row(Modifier.fillMaxWidth().offset(y = (-38).dp), Arrangement.Center) {
            RoundAction(Icons.Rounded.Add, tr("Spend"), hue.brush(), hue.solid, onAdd)
        }
        Column(Modifier.offset(y = (-26).dp).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            if (byYear.isNotEmpty()) Panel(padding = 14.dp) {
                YearBars(byYear.mapValues { (_, l) -> l.sumOf { it.amount } }, today.year, hue.solid)
            }
            byYear.forEach { (year, items) ->
                T("$year · ${rupees(items.sumOf { it.amount })}", 14.sp, 700, C.muted, Modifier.padding(top = 6.dp))
                Panel(padding = 0.dp) {
                    items.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(color = C.line)
                        EntryRow(e.note.ifBlank { p.name }, e.date.format(dates("d MMM")), rupees(e.amount), sign = -1) { onEdit(e.id) }
                    }
                }
            }
        }
    }
    if (editing) PocketDialog(p, isNew = false, canRemove = true, hasSpending = false, onDismiss = { editing = false }, onRemove = {
        editing = false; onChange(s.withoutProject(id), tr("{} removed", p.name))
    }, kind = "section") { editing = false; onChange(s.withProject(it), tr("{} saved", it.name)) }
}

/** One bar for each year from the first spending (up to fifteen years back), this year darkest. */
@Composable
private fun YearBars(totals: Map<Int, Long>, thisYear: Int, solid: Color) {
    val years = (maxOf(minOf(totals.keys.min(), thisYear), thisYear - 14)..thisYear).toList()
    val top = years.maxOf { totals[it] ?: 0 }.coerceAtLeast(1)
    val grow = entrance(totals)
    Column {
        Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = 8.dp)) {
            val slot = size.width / years.size
            val w = slot * 0.62f
            years.forEachIndexed { i, y ->
                val h = size.height * (totals[y] ?: 0) / top * grow
                if (h > 0f) drawRoundRect(
                    Brush.verticalGradient(
                        if (y == thisYear) listOf(lerp(solid, Color.White, 0.2f), solid) else listOf(solid.copy(alpha = 0.45f), solid.copy(alpha = 0.15f)),
                        startY = size.height - h, endY = size.height,
                    ),
                    Offset(slot * i + (slot - w) / 2, size.height - h), Size(w, h), CornerRadius(8.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            years.forEach { T("'" + (it % 100).toString().padStart(2, '0'), 10.sp, color = C.muted, align = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
    }
}
