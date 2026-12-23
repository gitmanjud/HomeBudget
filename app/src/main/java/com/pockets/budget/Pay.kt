package com.pockets.budget

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Something to pay every month, like rent. Each budget month gets its own [PayRow] from it. */
@Serializable
data class PayPlan(
    val id: Long, val name: String, val icon: String, val color: Int, val amount: Long,
    /** The loan that goes down when this is paid; 0 for none. */
    val loanId: Long = 0,
)

/** One thing to pay in one budget month. Changing it never changes other months. */
@Serializable
data class PayRow(
    val id: Long,
    /** The monthly plan it came from; 0 for one time only. */
    val planId: Long = 0,
    /** Start of the budget month it belongs to. */
    val month: Long,
    val name: String, val icon: String, val color: Int, val amount: Long,
    val loanId: Long = 0,
    val paidDay: Long? = null,
    val method: PayMethod = PayMethod.UPI,
    /** What this payment took off the loan and the loan's last payment before it, so it can be undone. */
    val loanPaid: Long = 0, val loanLast: Long? = null,
) {
    val art: Pocket get() = Pocket(0, name, icon, color, 0)
}

/** A loan payment made on the Loans page, or money that came back to us when [given] is true. */
@Serializable
data class LoanPay(
    val id: Long, val loanId: Long, val name: String, val given: Boolean, val amount: Long, val day: Long,
    val last: Long? = null,
)

// ---------- The monthly list ----------

/** The month's own rows. The current month also has older ones not paid yet, and any month has older ones paid in it. */
fun BudgetState.payRowsFor(p: Period): List<PayRow> = payRows.filter { r ->
    r.month == p.start || (r.month < p.start && (r.paidDay?.let { it in p } ?: (p.start == current.start)))
}.sortedWith(compareBy<PayRow> { it.month }.thenBy { it.id })

fun BudgetState.toPay(p: Period): Long = payRowsFor(p).filter { it.paidDay == null }.sumOf { it.amount }
fun BudgetState.paidIn(p: Period): Long = payRows.filter { r -> r.paidDay?.let { it in p } == true }.sumOf { it.amount }
fun BudgetState.incomeIn(p: Period): Long = income.filter { it.day in p }.sumOf { it.amount }

/** Adds this month's rows from the monthly plans. A plan for a loan that is fully paid adds nothing. */
fun BudgetState.withPayMonth(start: Long): BudgetState {
    var next = nextId
    val new = payPlans.filter { p -> loans.find { it.id == p.loanId }?.left != 0L }
        .map { PayRow(next++, it.id, start, it.name, it.icon, it.color, it.amount, it.loanId) }
    return copy(payRows = payRows + new, nextId = next)
}

/** Fills the list the first time, with the family's own payments. */
fun BudgetState.withFirstPayList(): BudgetState {
    if (payReady) return this
    var next = nextId
    val plans = listOf(
        PayPlan(next++, "Rent", "home", 0, 7000), PayPlan(next++, "Ani", "person", 2, 23000),
        PayPlan(next++, "Gadi", "car", 4, 23000), PayPlan(next++, "Rahul", "person", 5, 2000),
        PayPlan(next++, "Utility", "power", 1, 3000), PayPlan(next++, "EMI", "bank", 4, 22000),
        PayPlan(next++, "Gangu", "person", 3, 80), PayPlan(next++, "Loan", "bank", 0, 23000),
        PayPlan(next++, "Dress", "clothes", 2, 3000), PayPlan(next++, "Gym", "gym", 5, 3000),
    )
    return copy(payPlans = payPlans + plans, payReady = true, nextId = next).withPayMonth(current.start)
}

fun BudgetState.withPaid(id: Long, day: Long, method: PayMethod, amount: Long? = null): BudgetState {
    val s = withUnpaid(id)
    val row = s.payRows.find { it.id == id } ?: return this
    val sum = amount ?: row.amount
    val loan = s.loans.find { it.id == row.loanId }
    val off = minOf(sum, loan?.left ?: 0)
    return s.copy(
        payRows = s.payRows.map { if (it.id == id) it.copy(amount = sum, paidDay = day, method = method, loanPaid = off, loanLast = loan?.lastPaid) else it },
        loans = if (off == 0L) s.loans else s.loans.map { if (it.id == loan?.id) it.copy(paid = it.paid + off, lastPaid = day) else it },
    )
}

fun BudgetState.withUnpaid(id: Long): BudgetState {
    val row = payRows.find { it.id == id && it.paidDay != null } ?: return this
    return copy(
        payRows = payRows.map { if (it.id == id) it.copy(paidDay = null, loanPaid = 0, loanLast = null) else it },
        loans = if (row.loanPaid == 0L) loans else loans.map { l ->
            if (l.id != row.loanId) l
            else l.copy(paid = (l.paid - row.loanPaid).coerceAtLeast(0), lastPaid = if (l.lastPaid == row.paidDay) row.loanLast else l.lastPaid)
        },
    )
}

/** Saves a row. In the current month it also keeps the monthly plan in step; the plan's amount changes only when [amountStays]. */
fun BudgetState.withPayRow(row: PayRow, monthly: Boolean, amountStays: Boolean): BudgetState {
    if (row.id == 0L) {
        val plan = PayPlan(nextId, row.name, row.icon, row.color, row.amount, row.loanId)
        return copy(
            payPlans = if (monthly) payPlans + plan else payPlans,
            payRows = payRows + row.copy(id = nextId + 1, planId = if (monthly) plan.id else 0),
            nextId = nextId + 2,
        )
    }
    // Take the payment off first, so a changed amount or loan is counted once.
    var s = withUnpaid(row.id)
    var planId = row.planId
    if (row.month == current.start) when {
        monthly && s.payPlans.none { it.id == planId } -> {
            planId = s.nextId
            s = s.copy(payPlans = s.payPlans + PayPlan(planId, row.name, row.icon, row.color, row.amount, row.loanId), nextId = planId + 1)
        }
        monthly -> s = s.copy(payPlans = s.payPlans.map {
            if (it.id != planId) it
            else it.copy(name = row.name, icon = row.icon, color = row.color, loanId = row.loanId, amount = if (amountStays) row.amount else it.amount)
        })
        else -> { s = s.copy(payPlans = s.payPlans.filterNot { it.id == planId }); planId = 0 }
    }
    val clean = row.copy(planId = planId, paidDay = null, loanPaid = 0, loanLast = null)
    s = s.copy(payRows = s.payRows.map { if (it.id == row.id) clean else it })
    return if (row.paidDay == null) s else s.withPaid(row.id, row.paidDay, row.method)
}

/** Removes a row, and its monthly plan too when [always]. A payment already made stays in the records when only the plan ends. */
fun BudgetState.withoutPayRow(id: Long, always: Boolean): BudgetState {
    val row = payRows.find { it.id == id } ?: return this
    val s = if (always) copy(payPlans = payPlans.filterNot { it.id == row.planId }) else this
    if (always && row.paidDay != null) return s
    return s.withUnpaid(id).let { u -> u.copy(payRows = u.payRows.filterNot { it.id == id }) }
}

// ---------- Money that came ----------

fun BudgetState.withIncome(e: MoneyEntry): BudgetState =
    if (e.id == 0L) copy(income = income + e.copy(id = nextId), nextId = nextId + 1)
    else copy(income = income.map { if (it.id == e.id) e else it })

fun BudgetState.withoutIncome(id: Long) = copy(income = income.filterNot { it.id == id })

// ---------- Lines for History and Report, and for the To pay history ----------

enum class LineKind { INCOME, EXPENSE, POCKET, PAY, LOAN, LONG_TERM, SAVING, MOVE }

/** One line of History. [amount] is + for money in and − for money out; a move between pockets is neither and uses [moved]. */
data class MoneyLine(
    val kind: LineKind, val id: Long, val day: Long, val title: String, val detail: String, val amount: Long,
    val art: Pocket, val pockets: Set<Long> = emptySet(), val moved: Long = 0,
)

/** The To pay history: money that came and payments made during [p], newest first. Kept apart from [moneyLines]. */
fun BudgetState.payLines(p: Period): List<MoneyLine> {
    val lines = mutableListOf<MoneyLine>()
    income.filter { it.day in p }.forEach {
        lines += MoneyLine(LineKind.INCOME, it.id, it.day, it.note.ifBlank { tr("Money came") }, tr("Money in"), it.amount, Pocket(0, "Money came", "wallet", 5, 0))
    }
    payRows.forEach { r ->
        val day = r.paidDay ?: return@forEach
        if (day in p) lines += MoneyLine(LineKind.PAY, r.id, day, r.name, tr("Payment") + " · " + tr(r.method.label), -r.amount, r.art)
    }
    return lines.newestFirst()
}

private fun List<MoneyLine>.newestFirst() = sortedWith(compareByDescending<MoneyLine> { it.day }.thenByDescending { it.id })

/** Money in and out during [p] for History and Report, newest first. The To pay list has its own history. */
fun BudgetState.moneyLines(p: Period): List<MoneyLine> {
    val lines = mutableListOf<MoneyLine>()
    expensesIn(p).forEach { e ->
        val pocket = pocket(e.pocketId) ?: return@forEach
        val detail = tr(pocket.name) + " · " + tr(e.method.label) + if (e.repeatDay != null) " · " + tr("every month") else ""
        lines += MoneyLine(LineKind.EXPENSE, e.id, e.day, e.note.ifBlank { tr(pocket.name) }, detail, -e.amount, pocket, setOf(pocket.id))
    }
    extras.filter { it.day in p && it.pocketId in p.budgets }.forEach {
        val pocket = pocket(it.pocketId) ?: return@forEach
        val title = it.note.ifBlank { tr(if (it.amount > 0) "Money added" else "Money taken out") }
        lines += MoneyLine(LineKind.POCKET, it.id, it.day, title, tr(pocket.name), it.amount, pocket, setOf(pocket.id))
    }
    loanPays.filter { it.day in p }.forEach {
        lines += MoneyLine(LineKind.LOAN, it.id, it.day, it.name, tr("Loans"), if (it.given) it.amount else -it.amount, Pocket(0, it.name, "bank", if (it.given) 5 else 0, 0))
    }
    projectSpends.filter { it.day in p }.forEach { e ->
        val project = projects.find { it.id == e.projectId } ?: return@forEach
        lines += MoneyLine(LineKind.LONG_TERM, e.id, e.day, e.note.ifBlank { tr(project.name) }, tr("Long-term") + " · " + tr(project.name), -e.amount, project)
    }
    // Money put into savings has left our hand, so it is money out here.
    saved.filter { it.day in p }.forEach { e ->
        val box = boxes.find { it.id == e.boxId } ?: return@forEach
        lines += MoneyLine(LineKind.SAVING, e.id, e.day, e.note.ifBlank { tr(box.name) }, tr("Savings") + " · " + tr(box.name), -e.amount, box)
    }
    transfers.filter { it.day in p && (it.from in p.budgets || it.to in p.budgets) }.forEach {
        val from = pocket(it.from) ?: return@forEach
        val to = pocket(it.to) ?: return@forEach
        lines += MoneyLine(LineKind.MOVE, it.id, it.day, tr(from.name) + " → " + tr(to.name), tr("Moved"), 0, to, setOf(from.id, to.id), it.amount)
    }
    return lines.newestFirst()
}

val List<MoneyLine>.moneyIn: Long get() = filter { it.amount > 0 }.sumOf { it.amount }
val List<MoneyLine>.moneyOut: Long get() = -filter { it.amount < 0 }.sumOf { it.amount }

/** Where the money went, biggest first. */
fun List<MoneyLine>.spentByPlace(): List<Pair<Pocket, Long>> =
    filter { it.amount < 0 }.groupBy { it.art }.map { (art, l) -> art to -l.sumOf { it.amount } }.sortedByDescending { it.second }

/** Deletes a loan payment or a move between pockets, putting the money back. */
fun BudgetState.withoutLine(line: MoneyLine): BudgetState = when (line.kind) {
    LineKind.MOVE -> copy(transfers = transfers.filterNot { it.id == line.id })
    LineKind.LOAN -> {
        val pay = loanPays.find { it.id == line.id }
        if (pay == null) this
        else copy(
            loanPays = loanPays - pay,
            loans = loans.map { l ->
                if (l.id != pay.loanId) l
                else l.copy(paid = (l.paid - pay.amount).coerceAtLeast(0), lastPaid = if (l.lastPaid == pay.day) pay.last else l.lastPaid)
            },
        )
    }
    else -> this
}

/** The name of the budget month that starts on [start]. */
fun BudgetState.monthName(start: Long): String =
    (periods.find { it.start == start }?.labelDate ?: LocalDate.ofEpochDay(start)).format(dates("MMMM"))
