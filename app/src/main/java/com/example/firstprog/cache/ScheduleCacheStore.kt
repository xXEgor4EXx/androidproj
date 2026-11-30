package com.example.firstprog.cache

/**
 * Контракт локального хранилища кэша расписания.
 */
interface ScheduleCacheStore {
    fun get(groupId: Int): ScheduleCacheEntry?
    fun touch(groupId: Int, accessedAt: Long)
    fun put(entry: ScheduleCacheEntry)
    fun deleteOlderThan(cutoffUpdatedAt: Long)
    fun trimToMaxEntries(maxEntries: Int)
}
