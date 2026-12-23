package com.pockets.budget

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.AtomicFile
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import com.pockets.budget.ui.PocketsRoot
import com.pockets.budget.ui.PocketsTheme
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors

private const val CHANNEL = "budget"

class PocketsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Budget alerts and reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}

class MainActivity : ComponentActivity() {
    private val model: BudgetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        setContent {
            // Rebuild every screen when the language changes.
            val language = model.state.settings.language
            Lang.current = language
            key(language) { PocketsTheme(model.state.settings.color) { PocketsRoot(model) } }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }
}

/** All data lives in one private JSON file, written atomically. */
class Store(context: Context) {
    private val file = File(context.filesDir, "budget.json")
    private val json = Json { ignoreUnknownKeys = true; allowStructuredMapKeys = true }
    private val writer = Executors.newSingleThreadExecutor()

    fun load(today: LocalDate): BudgetState {
        if (!file.exists() && !File(file.path + ".new").exists()) return BudgetState.initial(today)
        return try {
            json.decodeFromString<BudgetState>(AtomicFile(file).readFully().decodeToString())
        } catch (e: Exception) {
            // Never overwrite data we could not read: keep it beside the new file.
            Log.e("Pockets", "Could not read saved budget", e)
            file.renameTo(File(file.parentFile, "budget-unreadable-${System.currentTimeMillis()}.json"))
            BudgetState.initial(today)
        }
    }

    fun save(state: BudgetState) {
        writer.execute {
            val atomic = AtomicFile(file)
            val out = atomic.startWrite()
            try {
                out.write(json.encodeToString(state).encodeToByteArray())
                atomic.finishWrite(out)
            } catch (e: Exception) {
                atomic.failWrite(out)
                Log.e("Pockets", "Could not save budget", e)
            }
        }
    }
}

class BudgetViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var state: BudgetState by mutableStateOf(store.load(today).refreshed(today))
        private set

    init {
        store.save(state)
        Reminder.schedule(app, state.settings.reminder, state.settings.reminderAt)
        DateAlarm.schedule(app, state.reminders)
    }

    fun refresh() {
        today = LocalDate.now()
        val next = state.refreshed(today)
        if (next != state) update(next)
    }

    fun update(next: BudgetState) {
        val before = state
        state = next.refreshed(today)
        store.save(state)
        if (before.settings.reminder != state.settings.reminder || before.settings.reminderAt != state.settings.reminderAt) {
            Reminder.schedule(getApplication(), state.settings.reminder, state.settings.reminderAt)
        }
        if (before.reminders != state.reminders) DateAlarm.schedule(getApplication(), state.reminders)
    }

    /** Saves an expense and, if it pushed a pocket past 80%, sends one alert. */
    fun saveExpense(e: Expense) {
        val before = state.statuses().associate { it.pocket.id to it.usedPercent }
        update(state.withExpense(e))
        if (!state.settings.warn) return
        state.statuses().filter { it.usedPercent >= 80 && (before[it.pocket.id] ?: 0) < 80 }.forEach {
            val text = if (it.left < 0) tr("{} over budget", rupees(-it.left)) else tr("{} left for {} days", rupees(it.left), state.daysLeft(today))
            notify(getApplication(), state.settings.color, it.pocket.id.toInt(), tr("{} is {}% used", tr(it.pocket.name), it.usedPercent), text)
        }
    }
}

fun canNotify(context: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun notify(context: Context, color: AppColor, id: Int, title: String, text: String) {
    if (!canNotify(context)) return
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat).setColor(color.argb.toInt())
        .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true).build()
    try {
        NotificationManagerCompat.from(context).notify(id, n)
    } catch (e: SecurityException) {
        Log.w("Pockets", "Notification permission was withdrawn", e)
    }
}

object Reminder {
    const val FIRE = "com.pockets.budget.REMIND"

    /** Inexact on purpose: a few minutes late is fine and needs no exact-alarm permission. [minutes] is the time of day. */
    fun schedule(context: Context, on: Boolean, minutes: Int) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 1, Intent(context, ReminderReceiver::class.java).setAction(FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(intent)
        if (!on) return
        val now = ZonedDateTime.now()
        var at = ZonedDateTime.of(LocalDate.now(), LocalTime.of(minutes / 60, minutes % 60), ZoneId.systemDefault())
        if (at <= now) at = at.plusDays(1)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), intent)
    }
}

/** One alarm for the next moment that any date reminder needs a notification. */
object DateAlarm {
    const val FIRE = "com.pockets.budget.DATE"

    fun schedule(context: Context, reminders: List<DateReminder>) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 2, Intent(context, ReminderReceiver::class.java).setAction(FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(intent)
        val now = ZonedDateTime.now()
        val next = reminders.flatMap { r -> r.before.map { ZonedDateTime.of(r.date.minusDays(it.toLong()), r.time, ZoneId.systemDefault()) } }
            .filter { it > now }.minOrNull() ?: return
        val at = next.toInstant().toEpochMilli()
        // Without the exact-alarm permission the phone may be some minutes late.
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    /** Shows today's reminders once, even if this runs again after a restart. */
    fun notifyDue(context: Context, color: AppColor, reminders: List<DateReminder>) {
        if (!canNotify(context)) return
        val today = LocalDate.now()
        val now = LocalTime.now()
        // Includes the time, so moving a reminder later on the same day notifies again.
        fun stamp(r: DateReminder) = today.toEpochDay() * 1440 + r.minutes
        val shown = context.getSharedPreferences("shown", Context.MODE_PRIVATE)
        reminders.filter { it.notifiesOn(today) && now >= it.time && shown.getLong("${it.id}", 0) != stamp(it) }.forEach {
            notify(context, color, 100_000 + it.id.toInt(), it.name, tr("Finishes {}", tr(it.whenText(today))))
            shown.edit().putLong("${it.id}", stamp(it)).apply()
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = Store(context).load(LocalDate.now())
        Lang.current = state.settings.language
        if (intent.action != Reminder.FIRE) {
            // The date alarm went off, or the phone restarted and may have missed it.
            DateAlarm.notifyDue(context, state.settings.color, state.reminders)
            DateAlarm.schedule(context, state.reminders)
            if (intent.action == DateAlarm.FIRE) return
        }
        if (!state.settings.reminder) return
        if (intent.action == Reminder.FIRE) {
            notify(context, state.settings.color, 9000, tr("Did you spend anything today?"), tr("Add it now so your pockets stay right."))
        }
        Reminder.schedule(context, true, state.settings.reminderAt)
    }
}
