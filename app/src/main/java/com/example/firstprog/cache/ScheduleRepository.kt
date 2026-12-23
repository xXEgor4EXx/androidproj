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
    CACHE_STALE_OFFLINE
}

/**
 * Результат загрузки расписания с метаданными о свежести кэша.
 */
data class ScheduleLoadResult(
    val response: ScheduleResponse,
    val source: ScheduleSource,
    val updatedAt: Long,
    val saved: Boolean = true
)

class ScheduleRepository(
    private val cacheStore: ScheduleCacheStore,
    private val fetchFromNetwork: suspend (Int) -> ScheduleResponse,
    private val gson: Gson = Gson(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxCacheEntries: Int = DEFAULT_MAX_ENTRIES,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun getSchedule(groupId: Int): ScheduleLoadResult =
        withContext(ioDispatcher) {
            val freshResponse = try {
                fetchFromNetwork(groupId)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                val entry = runCatching { cacheStore.get(groupId) }.getOrNull() ?: throw error
                val response = parseResponse(entry.scheduleJson) ?: throw error
                runCatching { cacheStore.touch(groupId, clock()) }
                return@withContext ScheduleLoadResult(
                    response, ScheduleSource.CACHE_STALE_OFFLINE, entry.updatedAt
                )
            }

            val savedAt = clock()
            val saved = runCatching {
                cacheStore.put(ScheduleCacheEntry(groupId, gson.toJson(freshResponse), savedAt, savedAt))
            }.isSuccess
            if (saved) runCatching { cacheStore.trimToMaxEntries(maxCacheEntries) }
            ScheduleLoadResult(freshResponse, ScheduleSource.NETWORK, savedAt, saved)
        }

    private fun parseResponse(json: String): ScheduleResponse? =
        runCatching { gson.fromJson(json, ScheduleResponse::class.java) }.getOrNull()

    companion object {
        const val DEFAULT_MAX_ENTRIES: Int = 10
    }
}
