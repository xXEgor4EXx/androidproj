package com.example.firstprog.cache

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Локальная база данных SQLite для хранения кэшированного расписания групп.
 */
class ScheduleDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION),
    ScheduleCacheStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CACHE (
                $COL_GROUP_ID INTEGER PRIMARY KEY,
                $COL_SCHEDULE_JSON TEXT NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_LAST_ACCESSED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CACHE")
        onCreate(db)
    }

    override fun get(groupId: Int): ScheduleCacheEntry? {
        val db = readableDatabase
        db.query(
            TABLE_CACHE,
            arrayOf(COL_GROUP_ID, COL_SCHEDULE_JSON, COL_UPDATED_AT, COL_LAST_ACCESSED_AT),
            "$COL_GROUP_ID = ?",
            arrayOf(groupId.toString()),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return ScheduleCacheEntry(
                groupId = cursor.getInt(cursor.getColumnIndexOrThrow(COL_GROUP_ID)),
                scheduleJson = cursor.getString(cursor.getColumnIndexOrThrow(COL_SCHEDULE_JSON)),
                updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT)),
                lastAccessedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_LAST_ACCESSED_AT))
            )
        }
    }

    override fun touch(groupId: Int, accessedAt: Long) {
        val values = ContentValues().apply {
            put(COL_LAST_ACCESSED_AT, accessedAt)
        }
        writableDatabase.update(
            TABLE_CACHE,
            values,
            "$COL_GROUP_ID = ?",
            arrayOf(groupId.toString())
        )
    }

    override fun put(entry: ScheduleCacheEntry) {
        val values = ContentValues().apply {
            put(COL_GROUP_ID, entry.groupId)
            put(COL_SCHEDULE_JSON, entry.scheduleJson)
            put(COL_UPDATED_AT, entry.updatedAt)
            put(COL_LAST_ACCESSED_AT, entry.lastAccessedAt)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_CACHE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override fun deleteOlderThan(cutoffUpdatedAt: Long) {
        writableDatabase.delete(
            TABLE_CACHE,
            "$COL_UPDATED_AT < ?",
            arrayOf(cutoffUpdatedAt.toString())
        )
    }

    override fun trimToMaxEntries(maxEntries: Int) {
        if (maxEntries <= 0) {
            writableDatabase.delete(TABLE_CACHE, null, null)
            return
        }
        // Вытеснение по алгоритму LRU: оставляем maxEntries самых недавно использованных групп.
        writableDatabase.execSQL(
            """
            DELETE FROM $TABLE_CACHE
            WHERE $COL_GROUP_ID NOT IN (
                SELECT $COL_GROUP_ID FROM $TABLE_CACHE
                ORDER BY $COL_LAST_ACCESSED_AT DESC
                LIMIT ?
            )
            """.trimIndent(),
            arrayOf(maxEntries)
        )
    }

    companion object {
        private const val DATABASE_NAME = "schedule_cache.db"
        private const val DATABASE_VERSION = 1

        private const val TABLE_CACHE = "schedule_cache"
        private const val COL_GROUP_ID = "group_id"
        private const val COL_SCHEDULE_JSON = "schedule_json"
        private const val COL_UPDATED_AT = "updated_at"
        private const val COL_LAST_ACCESSED_AT = "last_accessed_at"
    }
}
