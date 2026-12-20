package dev.stride.routine

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val OPEN_FOCUS = "dev.stride.routine.FOCUS"
private const val TIMER = -50
private const val COMPLETE = -51
private const val CHANNEL = "focus_timer"
private const val ALERT = "focus_finished"

enum class Action { START, PAUSE, RESUME, SAVE, DISCARD, RESTORE }

fun Context.timerCommand(action: Action, id: Long = 0, topic: String = "", minutes: Int = 0,
                         quiet: Boolean = false) {
    startForegroundService(Intent(this, FocusService::class.java).setAction(action.name)
        .putExtra("id", id).putExtra("topic", topic).putExtra("minutes", minutes).putExtra("quiet", quiet))
}

class FocusService : Service() {
    companion object {
        var alive = false
            private set
    }
    private val app get() = application as Stride
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private val rule by lazy { FocusRule(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private val wake by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Stride:Focus")
            .apply { setReferenceCounted(false) }
    }
    private var ticker: Job? = null
    private var latest = 0

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        alive = true
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Study timer", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(ALERT, "Session complete", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun notice(row: Session?): Notification {
        val done = row?.finished == true
        val open = PendingIntent.getActivity(this, 50, Intent(this, MainActivity::class.java)
            .setAction(OPEN_FOCUS), PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, if (done) ALERT else CHANNEL)
            .setSmallIcon(R.drawable.tick).setContentIntent(open).setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(!done).setAutoCancel(done).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
        if (row == null) return builder.setContentTitle("Stride · Study timer").build()
        val left = row.target - row.spent(SystemClock.elapsedRealtime())
        builder.setContentTitle(when {
            done -> "Session complete · ${durationText(row.elapsed)}"
            row.paused -> "Paused · ${clockText(left + 999)}"
            else -> "Studying ${row.name}"
        }).setContentText("${row.name} · ${row.topic}")
        if (done) return builder.build()
        if (!row.paused) builder.setUsesChronometer(true).setChronometerCountDown(true)
            .setWhen(System.currentTimeMillis() + left)
        fun control(action: Action, title: String, code: Int) {
            val intent = Intent(this, FocusService::class.java).setAction(action.name)
                .putExtra("id", row.id)
            val pending = PendingIntent.getForegroundService(this, code, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(Notification.Action.Builder(null, title, pending).build())
        }
        if (row.paused) control(Action.RESUME, "Resume", 52) else control(Action.PAUSE, "Pause", 53)
        control(Action.SAVE, "Finish & save", 54)
        return builder.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latest = startId
        startForeground(TIMER, notice(null))
        scope.launch {
            lock.withLock {
                val action = intent?.action?.let { Action.valueOf(it) } ?: Action.RESTORE
                val id = intent?.getLongExtra("id", 0) ?: 0
                var row = app.db.currentSession()
                if (row == null && action == Action.START && intent != null) {
                    val subject = app.db.item(id)
                    val minutes = intent.getIntExtra("minutes", 0)
                    val topic = intent.getStringExtra("topic").orEmpty().trim()
                    if (subject?.kind == STUDY && !subject.archived && minutes in 1..240 && topic.isNotBlank()) {
                        manager.cancel(COMPLETE)
                        val new = Session(subject = id, name = subject.name, topic = topic,
                            target = minutes * 60000L, boot = bootNumber(),
                            quiet = intent.getBooleanExtra("quiet", false))
                        row = new.copy(id = app.db.begin(new))
                    }
                }
                if (row == null) {
                    stopTimer(startId)
                    return@withLock
                }
                var value = row.checkpoint(SystemClock.elapsedRealtime(), bootNumber())
                if (id == row.id && !value.finished) {
                    when (action) {
                        Action.DISCARD -> {
                            app.db.discard(value)
                            stopTimer(startId)
                            return@withLock
                        }
                        Action.PAUSE -> value = value.copy(paused = true)
                        Action.RESUME -> value = value.copy(paused = false)
                        Action.SAVE -> value = value.copy(finished = true)
                        else -> Unit
                    }
                }
                app.db.change(value)
                if (value.finished || value.paused) stopTimer(startId, value)
                else if (startId == latest) runTimer(value, startId)
            }
        }
        return START_STICKY
    }

    private fun runTimer(value: Session, startId: Int) {
        ticker?.cancel()
        val remaining = value.target - value.elapsed
        if (wake.isHeld) wake.release()
        // Bounded to the user-selected countdown, never held during a break.
        wake.acquire(remaining + 10000)
        if (value.quiet) rule.enable() else rule.release()
        startForeground(TIMER, notice(value))
        ticker = scope.launch {
            var current = value
            while (isActive) {
                val left = current.target - current.spent(SystemClock.elapsedRealtime())
                delay(minOf(30000L, left))
                lock.withLock {
                    if (startId != latest) return@launch
                    current = current.checkpoint(SystemClock.elapsedRealtime(), bootNumber())
                    app.db.change(current)
                    if (current.finished || current.paused) {
                        stopTimer(startId, current)
                        return@launch
                    }
                }
            }
        }
    }

    private fun stopTimer(startId: Int, row: Session? = null) {
        if (startId != latest) return
        ticker?.cancel()
        if (wake.isHeld) wake.release()
        rule.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (manager.areNotificationsEnabled() && row != null) {
            if (row.paused && !row.finished) manager.notify(TIMER, notice(row))
            else if (row.elapsed >= row.target) manager.notify(COMPLETE, notice(row))
        }
        stopSelfResult(startId)
    }

    override fun onDestroy() {
        alive = false
        scope.cancel()
        if (wake.isHeld) wake.release()
        rule.release()
        super.onDestroy()
    }
}
