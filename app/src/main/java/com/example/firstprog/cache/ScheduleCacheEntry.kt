package com.example.firstprog.cache

import androidx.room.*

/**
 * Запись кэша расписания одной учебной группы в SQLite.
 */
@Entity(tableName = "schedule_cache")
data class ScheduleCacheEntry(
    @PrimaryKey @ColumnInfo(name = "group_id") val groupId: Int,
    @ColumnInfo(name = "schedule_json") val scheduleJson: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_accessed_at") val lastAccessedAt: Long
)
