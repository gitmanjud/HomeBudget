package com.pockets.budget

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class PayMethod(val label: String) { CASH("Cash"), UPI("UPI"), CARD("Card") }

/** The app's main colour, chosen in Settings. Names are saved, so never rename one. */
enum class AppColor(val label: String, val argb: Long) {
    PINK("Pink", 0xFFD6336C),
    PURPLE("Purple", 0xFF7C4DDB),
    BLUE("Blue", 0xFF1F6FC4),
    TEAL("Teal", 0xFF0B7A6F),
    ORANGE("Orange", 0xFFC2540A),
    GREY("Grey", 0xFF546378),
}

/** What happens to unspent money when a budget month closes. */
enum class Leftover(val label: String) {
    CARRY("Next month"),
    SAVINGS("Savings"),
    FRESH("Nothing"),
}

/**
 * A spending pocket, or a savings box (stored in [BudgetState.boxes], where [budget] is unused).
 * [leftover] is what happens to its unspent money at month end; null means the old shared setting.
 * [into] is the savings box that money goes to.
 */
@Serializable
data class Pocket(
    val id: Long, val name: String, val icon: String, val color: Int, val budget: Long,
    val leftover: Leftover? = null, val into: Long = 0,
)

@Serializable
data class Expense(
    val id: Long,
    val pocketId: Long,
    val amount: Long,
    val note: String,
    val day: Long,
    val method: PayMethod = PayMethod.UPI,
    /** Set only on the newest entry of a repeating series; holds the original day of month. */
    val repeatDay: Int? = null,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
}

/**
 * Money added (+) or taken out (−) by hand on a date: into a pocket, into the savings box [boxId] when that is set,
 * or spent on the long-term section [projectId] (education, farming) when that is set.
 */
@Serializable
data class MoneyEntry(
    val id: Long, val amount: Long, val note: String, val day: Long,
    val pocketId: Long = 0, val boxId: Long = 0, val projectId: Long = 0,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
}

/** One line in a savings box. [id] is 0 for money a pocket left over automatically. */
data class SavingLine(val id: Long, val boxId: Long, val amount: Long, val note: String, val day: Long, val auto: Boolean = false)

@Serializable
data class Transfer(val id: Long, val from: Long, val to: Long, val amount: Long, val day: Long)

/** Money we owe, or money owed to us when [given] is true. Payments here never touch the pockets. */
@Serializable
data class Loan(
    val id: Long,
    val name: String,
    val given: Boolean,
    val total: Long,
    val paid: Long = 0,
    val monthly: Long = 0,
    val dueDay: Int? = null,
    /** The day the loan was taken or given. */
    val start: Long,
    val lastPaid: Long? = null,
    /** Optional day by which the whole loan should be paid back. */
    val endDay: Long? = null,
) {
    val left: Long get() = (total - paid).coerceAtLeast(0)

    /** This month's due date until it is paid, then next month's. A date in the past means it is late. */
    fun nextDue(today: LocalDate): LocalDate? {
        if (dueDay == null || monthly == 0L || left == 0L) return null
        fun inMonth(d: LocalDate) = d.withDayOfMonth(minOf(dueDay, d.lengthOfMonth()))
        val due = inMonth(today)
        val paidThisMonth = lastPaid != null && lastPaid >= today.withDayOfMonth(1).toEpochDay()
        return if (paidThisMonth || due.toEpochDay() < start) inMonth(today.withDayOfMonth(1).plusMonths(1)) else due
    }
}

/** Something that finishes on a date, like a gas cylinder. [before] holds how many days ahead to notify; 0 is the day itself. */
@Serializable
data class DateReminder(
    val id: Long,
    val name: String,
    val day: Long,
    val before: Set<Int> = setOf(2, 1, 0),
    /** Months until the next one once this is done; 0 means it does not come back. */
    val repeatMonths: Int = 0,
    /** Time of day to notify, in minutes after midnight. */
    val minutes: Int = 9 * 60,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
    val time: LocalTime get() = LocalTime.of(minutes / 60, minutes % 60)

    fun notifiesOn(d: LocalDate) = before.any { day - it == d.toEpochDay() }

    /** True from the first notification day until it is marked done. */
    fun isNear(today: LocalDate) = day - (before.maxOrNull() ?: 0) <= today.toEpochDay()

    fun whenText(today: LocalDate): String = when (val n = day - today.toEpochDay()) {
        0L -> tr("today")
        1L -> tr("tomorrow")
        -1L -> tr("yesterday")
        else -> if (n > 0) tr("in {} days", n) else tr("{} days ago", -n)
    }
}

/** One budget month. [end] is inclusive. [budgets] is what each pocket was given. */
@Serializable
data class Period(
    val start: Long, val end: Long, val budgets: Map<Long, Long>,
    /** Shared rule from before each pocket had its own; used when [rules] has no entry. */
    val leftover: Leftover,
    val rules: Map<Long, Leftover> = emptyMap(),
    /** Savings box for each pocket whose rule is SAVINGS. */
    val into: Map<Long, Long> = emptyMap(),
) {
    operator fun contains(day: Long) = day in start..end
    fun rule(pocketId: Long) = rules[pocketId] ?: leftover
    /** The calendar month holding the middle of the period, so a 25 Dec - 24 Jan period reads "January". */
    val labelDate: LocalDate get() = LocalDate.ofEpochDay((start + end) / 2)
}

@Serializable
data class Settings(
    val startDay: Int = 1,
    val leftover: Leftover = Leftover.CARRY,
    val warn: Boolean = true,
    val reminder: Boolean = false,
    /** Daily reminder time, in minutes after midnight. */
    val reminderAt: Int = 21 * 60,
    val language: Language = Language.EN,
    val color: AppColor = AppColor.PINK,
)

data class PocketStatus(val pocket: Pocket, val available: Long, val spent: Long) {
    val left get() = available - spent
    val used: Float get() = if (available > 0) spent.toFloat() / available else if (spent > 0) 1f else 0f
    val usedPercent: Int get() = if (available > 0) (spent * 100 / available).toInt() else if (spent > 0) 100 else 0
}

@Serializable
data class BudgetState(
    val pockets: List<Pocket>,
    /** Every pocket ever made, so old reports keep their names after a pocket is removed. */
    val archived: List<Pocket> = emptyList(),
    val periods: List<Period>,
    val expenses: List<Expense> = emptyList(),
    val transfers: List<Transfer> = emptyList(),
    val loans: List<Loan> = emptyList(),
    val reminders: List<DateReminder> = emptyList(),
    /** Money added to or taken out of pockets by hand. */
    val extras: List<MoneyEntry> = emptyList(),
    /** Money put into or taken out of savings boxes. */
    val saved: List<MoneyEntry> = emptyList(),
    /** Savings boxes like Stocks or Gold. */
    val boxes: List<Pocket> = emptyList(),
    /** Long-term sections like Education or Farming: no budget, spent over the years. */
    val projects: List<Pocket> = emptyList(),
    /** Money spent on long-term sections. */
    val projectSpends: List<MoneyEntry> = emptyList(),
    /** Payments that come back every month. */
    val payPlans: List<PayPlan> = emptyList(),
    /** What there is to pay in each month, paid or not. */
    val payRows: List<PayRow> = emptyList(),
    /** Salary and other money that came. */
    val income: List<MoneyEntry> = emptyList(),
    /** Payments made on the Loans page. */
    val loanPays: List<LoanPay> = emptyList(),
    val settings: Settings = Settings(),
    val nextId: Long = 100,
) {
    val current: Period get() = periods.last()

    fun pocket(id: Long): Pocket? = pockets.find { it.id == id } ?: archived.find { it.id == id }

    fun expensesIn(period: Period, pocketId: Long? = null): List<Expense> = expenses
        .filter { it.day in period && it.pocketId in period.budgets && (pocketId == null || it.pocketId == pocketId) }
        .sortedWith(compareByDescending<Expense> { it.day }.thenByDescending { it.id })

    fun spent(period: Period, pocketId: Long): Long = expensesIn(period, pocketId).sumOf { it.amount }

    fun carriedInto(period: Period, pocketId: Long): Long {
        val previous = periods.getOrNull(periods.indexOf(period) - 1) ?: return 0
        if (previous.rule(pocketId) != Leftover.CARRY || pocketId !in previous.budgets) return 0
        return left(previous, pocketId).coerceAtLeast(0)
    }

    fun available(period: Period, pocketId: Long): Long =
        (period.budgets[pocketId] ?: 0) + carriedInto(period, pocketId) +
            transfers.filter { it.day in period && it.to == pocketId }.sumOf { it.amount } -
            transfers.filter { it.day in period && it.from == pocketId }.sumOf { it.amount } +
            extrasIn(period, pocketId).sumOf { it.amount }

    fun extrasIn(period: Period, pocketId: Long) = extras.filter { it.pocketId == pocketId && it.day in period }

    fun left(period: Period, pocketId: Long): Long = available(period, pocketId) - spent(period, pocketId)

    fun statuses(period: Period = current): List<PocketStatus> {
        val order = (pockets + archived).map { it.id }
        return period.budgets.keys.sortedBy { order.indexOf(it) }.mapNotNull { id ->
            pocket(id)?.let { PocketStatus(it, available(period, id), spent(period, id)) }
        }
    }

    /** The box a pocket's left-over goes to in [period]; the first box if that one was removed. */
    fun boxFor(period: Period, pocketId: Long): Long? =
        period.into[pocketId]?.takeIf { id -> boxes.any { it.id == id } } ?: boxes.firstOrNull()?.id

    /** Every savings line, newest first: entries added by hand and left-overs from closed months. */
    fun savingLines(): List<SavingLine> {
        val auto = periods.dropLast(1).flatMap { p ->
            p.budgets.keys.filter { p.rule(it) == Leftover.SAVINGS }.mapNotNull { id ->
                val amount = left(p, id)
                val box = boxFor(p, id)
                if (amount <= 0 || box == null) null
                else SavingLine(0, box, amount, tr("{} left over", tr(pocket(id)?.name ?: "Pocket")), p.end + 1, auto = true)
            }
        }
        return (saved.map { SavingLine(it.id, it.boxId, it.amount, it.note, it.day) } + auto)
            .sortedWith(compareByDescending<SavingLine> { it.day }.thenByDescending { it.id })
    }

    fun boxTotals(): Map<Long, Long> = savingLines().groupBy { it.boxId }.mapValues { (_, l) -> l.sumOf { it.amount } }

    /** Everything in savings boxes. */
    val savings: Long get() = boxTotals().filterKeys { id -> boxes.any { it.id == id } }.values.sum()

    /** Adds a "General" box when some left-over has to go to savings but no box exists yet. */
    fun withBoxIfNeeded(): BudgetState {
        if (boxes.isNotEmpty()) return this
        val needed = pockets.any { it.leftover == Leftover.SAVINGS } ||
            periods.dropLast(1).any { p -> p.budgets.keys.any { p.rule(it) == Leftover.SAVINGS && left(p, it) > 0 } }
        return if (!needed) this else copy(boxes = listOf(Pocket(nextId, "General", "piggy", 0, 0)), nextId = nextId + 1)
    }

    private fun periodFor(start: Long, end: Long) = Period(
        start, end, pockets.associate { it.id to it.budget }, settings.leftover,
        pockets.associate { it.id to (it.leftover ?: settings.leftover) },
        pockets.filter { it.into != 0L }.associate { it.id to it.into },
    )

    fun daysLeft(today: LocalDate): Int = (current.end - today.toEpochDay() + 1).toInt().coerceAtLeast(1)

    /** Opens any new budget months and posts repeating expenses that have come due. Safe to call often. */
    fun refreshed(today: LocalDate): BudgetState {
        var s = this
        while (s.current.end < today.toEpochDay()) {
            val start = LocalDate.ofEpochDay(s.current.end + 1)
            s = s.copy(periods = s.periods + s.periodFor(start.toEpochDay(), periodEnd(start, s.settings.startDay))).withPayMonth(start.toEpochDay())
        }
        s = s.withBoxIfNeeded()
        val active = s.pockets.map { it.id }.toSet()
        while (true) {
            val due = s.expenses.firstOrNull {
                it.repeatDay != null && it.pocketId in active && it.nextRepeat() <= today
            } ?: break
            val copy = due.copy(id = s.nextId, day = due.nextRepeat().toEpochDay())
            s = s.copy(
                expenses = s.expenses.map { if (it.id == due.id) it.copy(repeatDay = null) else it } + copy,
                nextId = s.nextId + 1,
            )
        }
        return s
    }

    fun withExpense(e: Expense): BudgetState =
        if (e.id == 0L) copy(expenses = expenses + e.copy(id = nextId), nextId = nextId + 1)
        else copy(expenses = expenses.map { if (it.id == e.id) e else it })

    fun withoutExpense(id: Long) = copy(expenses = expenses.filterNot { it.id == id })

    fun withTransfer(from: Long, to: Long, amount: Long, today: LocalDate) =
        copy(transfers = transfers + Transfer(nextId, from, to, amount, today.toEpochDay()), nextId = nextId + 1)

    /** Saves a pocket entry, a savings entry when it has a box, or long-term spending when it has a project. */
    fun withMoney(e: MoneyEntry): BudgetState {
        val list = when { e.projectId != 0L -> projectSpends; e.boxId != 0L -> saved; else -> extras }
        val isNew = e.id == 0L
        val next = if (isNew) list + e.copy(id = nextId) else list.map { if (it.id == e.id) e else it }
        val ids = if (isNew) nextId + 1 else nextId
        return when {
            e.projectId != 0L -> copy(projectSpends = next, nextId = ids)
            e.boxId != 0L -> copy(saved = next, nextId = ids)
            else -> copy(extras = next, nextId = ids)
        }
    }

    fun withoutMoney(id: Long) = copy(
        extras = extras.filterNot { it.id == id }, saved = saved.filterNot { it.id == id },
        projectSpends = projectSpends.filterNot { it.id == id },
    )

    fun withProject(p: Pocket): BudgetState =
        if (p.id <= 0L) copy(projects = projects + p.copy(id = nextId, budget = 0), nextId = nextId + 1)
        else copy(projects = projects.map { if (it.id == p.id) p else it })

    /** Removes a long-term section with all its spending. */
    fun withoutProject(id: Long) = copy(projects = projects.filterNot { it.id == id }, projectSpends = projectSpends.filterNot { it.projectId == id })

    fun spentOn(projectId: Long) = projectSpends.filter { it.projectId == projectId }.sumOf { it.amount }

    val longTermSpent: Long get() = projects.sumOf { spentOn(it.id) }

    fun withBox(b: Pocket): BudgetState =
        if (b.id <= 0L) copy(boxes = boxes + b.copy(id = nextId, budget = 0), nextId = nextId + 1)
        else copy(boxes = boxes.map { if (it.id == b.id) b else it })

    /** Removes a box with everything added to it by hand. */
    fun withoutBox(id: Long) = copy(boxes = boxes.filterNot { it.id == id }, saved = saved.filterNot { it.boxId == id })

    fun withLoan(l: Loan): BudgetState =
        if (l.id == 0L) copy(loans = loans + l.copy(id = nextId), nextId = nextId + 1)
        else copy(loans = loans.map { if (it.id == l.id) l else it })

    fun withoutLoan(id: Long) = copy(loans = loans.filterNot { it.id == id })

    /** Paying a loan that is also on the To pay list ticks it there, so it is not paid twice. */
    fun withLoanPayment(id: Long, amount: Long, today: LocalDate): BudgetState {
        val loan = loans.find { it.id == id } ?: return this
        val day = today.toEpochDay()
        payRowsFor(current).firstOrNull { it.loanId == id && it.paidDay == null && amount >= it.amount }?.let { return withPaid(it.id, day, it.method, amount) }
        return copy(
            loans = loans.map { if (it.id == id) it.copy(paid = it.paid + amount, lastPaid = day) else it },
            loanPays = loanPays + LoanPay(nextId, id, loan.name, loan.given, amount, day, loan.lastPaid),
            nextId = nextId + 1,
        )
    }

    fun withReminder(r: DateReminder): BudgetState =
        if (r.id == 0L) copy(reminders = reminders + r.copy(id = nextId), nextId = nextId + 1)
        else copy(reminders = reminders.map { if (it.id == r.id) r else it })

    fun withoutReminder(id: Long) = copy(reminders = reminders.filterNot { it.id == id })

    /** A repeating reminder starts again from [today], because that is when the new cylinder starts. */
    fun withReminderDone(id: Long, today: LocalDate) = copy(reminders = reminders.mapNotNull {
        when {
            it.id != id -> it
            it.repeatMonths == 0 -> null
            else -> it.copy(day = today.plusMonths(it.repeatMonths.toLong()).toEpochDay())
        }
    })

    /** Applies the budget screen. A pocket with id 0 is new; a pocket missing from [edited] is removed. */
    fun withPlan(edited: List<Pocket>, newSettings: Settings, today: LocalDate): BudgetState {
        var next = nextId
        val kept = edited.map { if (it.id <= 0L) it.copy(id = next++) else it }
        val ids = kept.map { it.id }.toSet()
        val end = if (newSettings.startDay == settings.startDay) current.end else periodEnd(today, newSettings.startDay)
        return copy(
            pockets = kept,
            archived = archived + pockets.filter { it.id !in ids },
            periods = periods.dropLast(1) + current.copy(
                end = end, budgets = kept.associate { it.id to it.budget }, leftover = newSettings.leftover,
                rules = kept.associate { it.id to (it.leftover ?: newSettings.leftover) },
                into = kept.filter { it.into != 0L }.associate { it.id to it.into },
            ),
            settings = newSettings,
            nextId = next,
        ).withBoxIfNeeded()
    }

    companion object {
        /** A new install starts empty; the family adds its own pockets. */
        fun initial(today: LocalDate): BudgetState {
            val start = today.withDayOfMonth(1)
            return BudgetState(
                pockets = emptyList(),
                periods = listOf(Period(start.toEpochDay(), periodEnd(start, 1), emptyMap(), Leftover.CARRY)),
            )
        }
    }
}

private fun Expense.nextRepeat(): LocalDate {
    val month = date.plusMonths(1)
    return month.withDayOfMonth(minOf(repeatDay ?: month.dayOfMonth, month.lengthOfMonth()))
}

/** Last day of a budget month that contains [from], when months start on [startDay] (1-31; short months use their last day). */
fun periodEnd(from: LocalDate, startDay: Int): Long {
    fun startIn(month: LocalDate) = month.withDayOfMonth(minOf(startDay, month.lengthOfMonth()))
    var next = startIn(from)
    if (next <= from) next = startIn(from.withDayOfMonth(1).plusMonths(1))
    return next.toEpochDay() - 1
}

/** 150000 -> "1,50,000" (Indian grouping). */
fun grouped(n: Long): String {
    val digits = abs(n).toString()
    val head = digits.dropLast(3)
    val body = if (head.isEmpty()) digits
    else head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    return if (n < 0) "−$body" else body
}

fun rupees(n: Long): String = if (n < 0) "−₹${grouped(-n)}" else "₹${grouped(n)}"

/** "450 vegetables" or "₹1,200 for milk" -> amount and note. */
fun parseSpoken(spoken: String): Pair<Long, String>? {
    val text = plainDigits(spoken)
    val match = Regex("""\d[\d,]*(\.\d+)?""").find(text) ?: return null
    val amount = match.value.replace(",", "").substringBefore('.').toLongOrNull() ?: return null
    if (amount !in 1..MAX_AMOUNT) return null
    val note = text.removeRange(match.range)
        .replace(Regex("""(?i)₹|\b(rs|rupees?|rupaye|spent|paid|for|on)\b\.?"""), " ")
        // Kannada and Marathi words for rupees.
        .replace(Regex("""ರೂಪಾಯಿಗಳು|ರೂಪಾಯಿ|ರೂ\.?|रुपये|रुपया|रु\.?"""), " ")
        .replace(Regex("""\s+"""), " ").trim()
    return amount to note.replaceFirstChar { it.uppercase() }
}

const val MAX_AMOUNT = 99_99_999L

fun daysBetween(a: Long, b: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(a), b)

/** What was said on Home: the amount, where it goes (see [voiceTargets]), money in or out, and the rest as a note. */
data class VoiceGuess(val amount: Long?, val targetId: Long?, val adding: Boolean, val note: String)

/** Everything money can be spoken into: pockets, savings boxes, long-term sections, payments not made yet and unfinished loans. Ids never repeat across these. */
fun BudgetState.voiceTargets(): List<Pocket> =
    pockets + boxes + projects + payRowsFor(current).filter { it.paidDay == null }.map { it.art.copy(id = it.id) } + loans.filter { it.left > 0 }.map { Pocket(it.id, it.name, "bank", if (it.given) 5 else 0, 0) }

private val AddWords = Regex("""(?i)\b(add|added|plus|deposit|credit|put)\b|ಸೇರಿಸಿ|ಸೇರಿಸು|ಜಮೆ|ಜಮಾ|जमा|जोडा|जोड""")
private val SpendWords = Regex("""(?i)\b(spend|spent|expense|minus|pay|withdraw|withdrew|take out|took out)\b|ಹಿಂಪಡೆ|काढा|काढले|ಖರ್ಚು|खर्च""")
private val LinkWords = Regex("""(?i)\b(to|into|in|from|the)\b""")

/**
 * Finds a pocket, savings box, long-term section or loan by its name in any of the three languages; the longest name wins.
 * Saying "add" means money in. A savings box takes money in unless a word like "withdraw" is said.
 */
fun guessVoice(heard: String, s: BudgetState): VoiceGuess {
    var text = plainDigits(heard)
    // A name has to start a word, but may have an ending, as in Kannada and Marathi.
    fun find(name: String) = Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(name), RegexOption.IGNORE_CASE)
    val target = s.voiceTargets().flatMap { p -> listOfNotNull(p.name, Kannada[p.name], Marathi[p.name]).map { p to it } }
        .filter { (_, name) -> name.isNotBlank() && find(name).containsMatchIn(text) }
        .maxByOrNull { it.second.length }
    if (target != null) text = text.replace(find(target.second), " ")
    val toBox = target != null && s.boxes.any { it.id == target.first.id }
    val adding = AddWords.containsMatchIn(text) || (toBox && !SpendWords.containsMatchIn(text))
    text = text.replace(AddWords, " ").replace(SpendWords, " ").replace(LinkWords, " ")
    val parsed = parseSpoken(text)
    return VoiceGuess(parsed?.first ?: s.payRows.find { it.id == target?.first?.id }?.amount, target?.first?.id, adding, parsed?.second ?: "")
}