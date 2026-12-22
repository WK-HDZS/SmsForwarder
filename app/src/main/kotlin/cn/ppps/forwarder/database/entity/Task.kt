package cn.ppps.forwarder.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

/**
 * Legacy Room schema kept only so existing v21 databases still open without a
 * migration. Automatic tasks are removed; no app code reads or writes rows.
 */
@Entity(tableName = "Task")
data class Task(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    @ColumnInfo(name = "type", defaultValue = "1") var type: Int = 1,
    @ColumnInfo(name = "name", defaultValue = "") val name: String = "",
    @ColumnInfo(name = "description", defaultValue = "") val description: String = "",
    @ColumnInfo(name = "conditions", defaultValue = "") val conditions: String = "",
    @ColumnInfo(name = "actions", defaultValue = "") val actions: String = "",
    @ColumnInfo(name = "status", defaultValue = "1") var status: Int = 1,
    @ColumnInfo(name = "last_exec_time") var lastExecTime: Date = Date(),
    @ColumnInfo(name = "next_exec_time") var nextExecTime: Date = Date(),
)
