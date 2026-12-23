package com.example.firstprog

import com.example.firstprog.cache.ScheduleCacheEntry
import com.example.firstprog.cache.ScheduleCacheStore
import com.example.firstprog.cache.ScheduleRepository
import com.example.firstprog.cache.ScheduleSource
import com.example.firstprog.network.DaySchedule
import com.example.firstprog.network.Lesson
import com.example.firstprog.network.MonthSchedule
import com.example.firstprog.network.ScheduleResponse
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ScheduleRepositoryTest {

    private val gson = Gson()

    private fun sampleResponse(subj: String): ScheduleResponse = ScheduleResponse(
        months = listOf(
            MonthSchedule(
                name = "Сентябрь",
                number = 9,
                sched = listOf(
                    DaySchedule(
                        datePair = "01.09.2026",
                        dayWeek = "Вторник",
                        dayWeekShort = "Вт",
                        lessons = listOf(Lesson(timeStart = "09:00", subjName = subj))
                    )
                )
            )
        )
    )

    private class FakeCacheStore : ScheduleCacheStore {
        val entries = LinkedHashMap<Int, ScheduleCacheEntry>()
        var lastTrimmedMax: Int? = null

        override fun get(groupId: Int): ScheduleCacheEntry? = entries[groupId]

        override fun touch(groupId: Int, accessedAt: Long) {
            val existing = entries[groupId] ?: return
            entries[groupId] = existing.copy(lastAccessedAt = accessedAt)
        }

        override fun put(entry: ScheduleCacheEntry) {
            entries[entry.groupId] = entry
        }

        override fun trimToMaxEntries(maxEntries: Int) {
            lastTrimmedMax = maxEntries
            if (entries.size <= maxEntries) return
            val keepIds = entries.values
                .sortedByDescending { it.lastAccessedAt }
                .take(maxEntries)
                .map { it.groupId }
                .toSet()
            entries.keys.retainAll(keepIds)
        }
    }

    @Test
    fun freshCache_networkFailure_returnsSavedGroup() = runBlocking {
        var now = 1_000_000L
        val store = FakeCacheStore()
        store.put(
            ScheduleCacheEntry(
                groupId = 42,
                scheduleJson = gson.toJson(sampleResponse("Математика")),
                updatedAt = now - 60_000L,
                lastAccessedAt = now - 60_000L
            )
        )

        var networkCalls = 0
        val repo = ScheduleRepository(
            cacheStore = store,
            fetchFromNetwork = {
                networkCalls++
                throw IOException("offline")
            },
            gson = gson,
            clock = { now },
            ioDispatcher = Dispatchers.Unconfined
        )

        val result = repo.getSchedule(42)

        assertEquals(1, networkCalls)
        assertEquals(ScheduleSource.CACHE_STALE_OFFLINE, result.source)
        assertEquals("Математика", result.response.months.first().sched.first().lessons.first().subjName)
        assertEquals(now, store.get(42)?.lastAccessedAt)
    }

    @Test
    fun expiredCache_fetchesNetworkAndUpdatesStore() = runBlocking {
        val now = 10_000_000_000L
        val store = FakeCacheStore()
        store.put(
            ScheduleCacheEntry(
                groupId = 7,
                scheduleJson = gson.toJson(sampleResponse("Старое")),
                updatedAt = now - 86_400_000L - 1_000L,
                lastAccessedAt = now - 86_400_000L - 1_000L
            )
        )

        val repo = ScheduleRepository(
            cacheStore = store,
            fetchFromNetwork = { sampleResponse("Новое") },
            gson = gson,
            clock = { now },
            ioDispatcher = Dispatchers.Unconfined
        )

        val result = repo.getSchedule(7)

        assertEquals(ScheduleSource.NETWORK, result.source)
        assertEquals("Новое", result.response.months.first().sched.first().lessons.first().subjName)
        assertEquals(now, store.get(7)?.updatedAt)
        assertEquals(ScheduleRepository.DEFAULT_MAX_ENTRIES, store.lastTrimmedMax)
    }

    @Test
    fun networkFailureWithStaleCache_returnsOfflineFallback() = runBlocking {
        val now = 10_000_000_000L
        val staleTime = now - 86_400_000L - 5_000L
        val store = FakeCacheStore()
        store.put(
            ScheduleCacheEntry(
                groupId = 15,
                scheduleJson = gson.toJson(sampleResponse("История")),
                updatedAt = staleTime,
                lastAccessedAt = staleTime
            )
        )

        val repo = ScheduleRepository(
            cacheStore = store,
            fetchFromNetwork = { throw IOException("No internet") },
            gson = gson,
            clock = { now },
            ioDispatcher = Dispatchers.Unconfined
        )

        val result = repo.getSchedule(15)

        assertEquals(ScheduleSource.CACHE_STALE_OFFLINE, result.source)
        assertEquals(staleTime, result.updatedAt)
        assertEquals("История", result.response.months.first().sched.first().lessons.first().subjName)
    }

    @Test
    fun openingGroup_refreshesFreshCache() = runBlocking {
        val now = 5_000_000L
        val store = FakeCacheStore()
        store.put(
            ScheduleCacheEntry(
                groupId = 1,
                scheduleJson = gson.toJson(sampleResponse("Из кэша")),
                updatedAt = now - 1_000L,
                lastAccessedAt = now - 1_000L
            )
        )

        var networkCalls = 0
        val repo = ScheduleRepository(
            cacheStore = store,
            fetchFromNetwork = {
                networkCalls++
                sampleResponse("С сервера")
            },
            gson = gson,
            clock = { now },
            ioDispatcher = Dispatchers.Unconfined
        )

        val result = repo.getSchedule(1)

        assertEquals(1, networkCalls)
        assertEquals(ScheduleSource.NETWORK, result.source)
        assertEquals("С сервера", result.response.months.first().sched.first().lessons.first().subjName)
    }

    @Test
    fun eviction_trimsOldEntriesBeyondMax() = runBlocking {
        var now = 1_000_000L
        val store = FakeCacheStore()
        val repo = ScheduleRepository(
            cacheStore = store,
            fetchFromNetwork = { id -> sampleResponse("Предмет $id") },
            gson = gson,
            clock = { now },
            maxCacheEntries = 2,
            ioDispatcher = Dispatchers.Unconfined
        )

        repo.getSchedule(1)
        now += 1000
        repo.getSchedule(2)
        now += 1000
        repo.getSchedule(3)

        assertEquals(2, store.entries.size)
        assertTrue(store.entries.containsKey(2))
        assertTrue(store.entries.containsKey(3))
    }
}
