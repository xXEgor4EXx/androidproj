package com.example.firstprog.cache

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "group_directory")
data class GroupDirectory(@PrimaryKey val id: Int = 1, val json: String)

@Dao
interface ScheduleDao : ScheduleCacheStore {
    @Query("SELECT * FROM schedule_cache WHERE group_id = :groupId")
    override fun get(groupId: Int): ScheduleCacheEntry?

    @Query("UPDATE schedule_cache SET last_accessed_at = :accessedAt WHERE group_id = :groupId")
    override fun touch(groupId: Int, accessedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override fun put(entry: ScheduleCacheEntry)

    @Query("""DELETE FROM schedule_cache WHERE group_id NOT IN (
        SELECT group_id FROM schedule_cache ORDER BY last_accessed_at DESC, group_id DESC LIMIT :maxEntries
    )""")
    override fun trimToMaxEntries(maxEntries: Int)

    @Query("SELECT json FROM group_directory WHERE id = 1")
    fun directory(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveDirectory(entry: GroupDirectory)
}

@Database(entities = [ScheduleCacheEntry::class, GroupDirectory::class], version = 2, exportSchema = false)
abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun schedules(): ScheduleDao

    companion object {
        @Volatile private var instance: ScheduleDatabase? = null

        // SQLiteOpenHelper v1 allowed NULL in the primary key declaration.
        val migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE schedule_cache RENAME TO old_schedule")
                db.execSQL("""CREATE TABLE schedule_cache (
                    group_id INTEGER NOT NULL PRIMARY KEY, schedule_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL, last_accessed_at INTEGER NOT NULL)""")
                db.execSQL("""INSERT INTO schedule_cache SELECT group_id, schedule_json,
                    updated_at, last_accessed_at FROM old_schedule""")
                db.execSQL("DROP TABLE old_schedule")
                db.execSQL("CREATE TABLE group_directory (id INTEGER NOT NULL PRIMARY KEY, json TEXT NOT NULL)")
            }
        }

        fun get(context: Context): ScheduleDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, ScheduleDatabase::class.java, "schedule_cache.db"
            ).addMigrations(migration).build().also { instance = it }
        }
    }
}
