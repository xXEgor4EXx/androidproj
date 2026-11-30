package com.example.firstprog.cache

import com.example.firstprog.network.ScheduleResponse
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Источник данных, из которого было получено расписание.
 */
enum class ScheduleSource {
    NETWORK,
    CACHE_FRESH,
    CACHE_STALE_OFFLINE
}

/**
 * Результат загрузки расписания с метаданными о свежести кэша.
 */
data class ScheduleLoadResult(
    val response: ScheduleResponse,
    val source: ScheduleSource,
    val updatedAt: Long
)

/**
 * Репозиторий расписания, реализующий стратегию Cache-Aside (чтение на стороне):
 * 1. Проверка локального SQLite-кэша с TTL (по умолчанию 3 часа).
 * 2. При промахе или истечении TTL — запрос в сеть и сохранение в SQLite.
 * 3. При ошибке сети — офлайн-фоллбэк на устаревший кэш, если он есть.
 * 4. Вытеснение старых записей по возрасту и ограничение размера по LRU.
 */
class ScheduleRepository(
    private val cacheStore: ScheduleCacheStore,
    private val fetchFromNetwork: suspend (Int) -> ScheduleResponse,
    private val gson: Gson = Gson(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxStaleAgeMs: Long = DEFAULT_MAX_STALE_AGE_MS,
    private val maxCacheEntries: Int = DEFAULT_MAX_ENTRIES,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun getSchedule(groupId: Int, forceRefresh: Boolean = false): ScheduleLoadResult =
        withContext(ioDispatcher) {
            val now = clock()
            val cachedEntry = runCatching { cacheStore.get(groupId) }.getOrNull()
            val cachedResponse = cachedEntry?.let { parseResponse(it.scheduleJson) }

            if (!forceRefresh && cachedEntry != null && cachedResponse != null) {
                val ageMs = now - cachedEntry.updatedAt
                if (ageMs in 0 until ttlMs) {
                    runCatching { cacheStore.touch(groupId, now) }
                    return@withContext ScheduleLoadResult(
                        response = cachedResponse,
                        source = ScheduleSource.CACHE_FRESH,
                        updatedAt = cachedEntry.updatedAt
                    )
                }
            }

            try {
                val freshResponse = fetchFromNetwork(groupId)
                val savedAt = clock()
                val json = gson.toJson(freshResponse)
                runCatching {
                    cacheStore.put(
                        ScheduleCacheEntry(
                            groupId = groupId,
                            scheduleJson = json,
                            updatedAt = savedAt,
                            lastAccessedAt = savedAt
                        )
                    )
                    cacheStore.deleteOlderThan(savedAt - maxStaleAgeMs)
                    cacheStore.trimToMaxEntries(maxCacheEntries)
                }
                ScheduleLoadResult(
                    response = freshResponse,
                    source = ScheduleSource.NETWORK,
                    updatedAt = savedAt
                )
            } catch (networkError: Exception) {
                if (networkError is CancellationException) throw networkError
                if (cachedEntry != null && cachedResponse != null) {
                    runCatching { cacheStore.touch(groupId, now) }
                    ScheduleLoadResult(
                        response = cachedResponse,
                        source = ScheduleSource.CACHE_STALE_OFFLINE,
                        updatedAt = cachedEntry.updatedAt
                    )
                } else {
                    throw networkError
                }
            }
        }

    private fun parseResponse(json: String): ScheduleResponse? =
        runCatching { gson.fromJson(json, ScheduleResponse::class.java) }.getOrNull()

    companion object {
        const val DEFAULT_TTL_MS: Long = 3L * 60L * 60L * 1000L
        const val DEFAULT_MAX_STALE_AGE_MS: Long = 7L * 24L * 60L * 60L * 1000L
        const val DEFAULT_MAX_ENTRIES: Int = 10
    }
}
