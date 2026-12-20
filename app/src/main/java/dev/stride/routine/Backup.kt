package dev.stride.routine

import android.database.Cursor
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

private val tables = listOf("Routine", "Mark", "PlanItem", "Revision", "Selection", "Session", "PlannerRecord")
private val fields = mapOf(
    "Routine" to "id title minutes slot steps days reminder since until role",
    "Mark" to "day task complete checked",
    "PlanItem" to "id kind name steps archived",
    "Revision" to "id subject day time",
    "Selection" to "day item kind name steps selected complete checked",
    "Session" to "id subject name topic target day started elapsed anchor boot paused finished quiet",
    "PlannerRecord" to "id category day label details amount"
).mapValues { it.value.split(" ") }
private val textFields = setOf("title", "steps", "days", "reminder", "role", "checked",
    "kind", "name", "topic", "category", "label", "details")

class Backup(private val store: Store) {
    suspend fun export(): String = store.withTransaction {
        val db = store.openHelper.writableDatabase
        val root = JSONObject().put("format", "stride").put("version", 2)
        for (table in tables) {
            val rows = JSONArray()
            db.query("SELECT * FROM $table").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until cursor.columnCount) {
                        row.put(cursor.getColumnName(i), if (cursor.getType(i) == Cursor.FIELD_TYPE_INTEGER)
                            cursor.getLong(i) else cursor.getString(i))
                    }
                    if (table != "Session" || row.getLong("finished") == 1L) rows.put(row)
                }
            }
            root.put(table, rows)
        }
        root.toString()
    }

    // Validate all records before opening the write transaction. Identifiers come
    // exclusively from the fixed schema above. Values are always bound parameters.
    suspend fun restore(json: String) {
        val root = JSONObject(json)
        val version = root.getInt("version")
        require(root.getString("format") == "stride" && version in 1..2) { "Unsupported backup" }
        val data = tables.associateWith { table ->
            val rows = if (version == 1 && table == "PlannerRecord") JSONArray() else root.getJSONArray(table)
            require(rows.length() <= 100000) { "Too many records" }
            val columns = fields.getValue(table)
            (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                require(row.length() == columns.size)
                columns.map { column ->
                    val value = row.get(column)
                    require(if (column in textFields) value is String else value is Number)
                    value
                }.toTypedArray()
            }
        }
        require(data.getValue("Session").all { (it[11] as? Number)?.toLong() == 1L }) { "Active session in backup" }
        require(data.getValue("PlannerRecord").all { row ->
            val category = row[1] as String
            val day = (row[2] as Number).toLong()
            val amount = (row[5] as Number).toLong()
            category in setOf("shift", "review", "practice", "sleep", "goal") &&
                day in -25567L..84370L && amount in 0..1440 &&
                (category != "review" || amount <= 4)
        }) { "Invalid planner entry" }
        store.withTransaction {
            val db = store.openHelper.writableDatabase
            check(store.journal().currentSession() == null) { "Finish or discard the active focus session first" }
            for (table in tables.asReversed()) db.execSQL("DELETE FROM $table")
            for (table in tables) {
                val columns = fields.getValue(table)
                val sql = "INSERT INTO $table (${columns.joinToString()}) VALUES (${columns.joinToString { "?" }})"
                for (row in data.getValue(table)) db.execSQL(sql, row)
            }
            // Raw writes bypass Room's generated DAO invalidation triggers until
            // the observed tables are registered. Notify observers after commit.
            store.invalidationTracker.refreshAsync()
        }
        store.invalidationTracker.refreshAsync()
    }
}
