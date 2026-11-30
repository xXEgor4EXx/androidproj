package com.example.firstprog.cache

/**
 * Запись кэша расписания одной учебной группы в SQLite.
 */
data class ScheduleCacheEntry(
    val groupId: Int,
    val scheduleJson: String,
    val updatedAt: Long,
    val lastAccessedAt: Long
)
