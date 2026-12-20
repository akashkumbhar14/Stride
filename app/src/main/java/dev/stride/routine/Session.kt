package dev.stride.routine

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate
import java.util.Locale

val upgradeFocus = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE Session (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            subject INTEGER NOT NULL, name TEXT NOT NULL, topic TEXT NOT NULL, target INTEGER NOT NULL,
            day INTEGER NOT NULL, started INTEGER NOT NULL, elapsed INTEGER NOT NULL, anchor INTEGER NOT NULL,
            boot INTEGER NOT NULL, paused INTEGER NOT NULL, finished INTEGER NOT NULL, quiet INTEGER NOT NULL)""")
    }
}

fun Context.bootNumber() = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)

// Use elapsedRealtime for the interval. Civil time is only for displaying the start date.
@Entity
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: Long, val name: String, val topic: String, val target: Long,
    val day: Long = LocalDate.now().toEpochDay(),
    val started: Long = System.currentTimeMillis(),
    val elapsed: Long = 0,
    val anchor: Long = SystemClock.elapsedRealtime(),
    val boot: Int,
    val paused: Boolean = false,
    val finished: Boolean = false,
    val quiet: Boolean = false
) {
    fun spent(now: Long): Long = if (finished || paused) elapsed
        else (elapsed + (now - anchor).coerceAtLeast(0)).coerceAtMost(target)

    fun checkpoint(now: Long, bootNumber: Int): Session {
        if (finished) return this
        if (bootNumber != boot || now < anchor)
            return copy(anchor = now, boot = bootNumber, paused = true)
        val measured = spent(now)
        return copy(elapsed = measured, anchor = now, finished = measured >= target)
    }
}

fun clockText(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d",
        seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}

fun durationText(ms: Long): String {
    val seconds = ms / 1000
    return listOfNotNull(if (seconds >= 3600) "${seconds / 3600}h" else null,
        if (seconds / 60 % 60 != 0L) "${seconds / 60 % 60}m" else null,
        if (seconds % 60 != 0L || seconds == 0L) "${seconds % 60}s" else null).joinToString(" ")
}
