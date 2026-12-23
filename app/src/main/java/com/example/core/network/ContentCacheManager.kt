package com.example.core.network

import com.example.core.database.ApiCacheDao
import com.example.core.database.ApiCacheEntity
import com.squareup.moshi.JsonAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Collections

data class CachedValue<T>(
    val value: T,
    val fromCache: Boolean,
    val isStaleFallback: Boolean = false,
    val ageSeconds: Long = 0L
)

/**
 * Двухуровневый потокобезопасный кэш API-ответов:
 * - L1: LRU-кэш в памяти (мгновенный доступ без сериализации).
 * - L2: Постоянный SQLite-кэш в Room с TTL и офлайн-фолбеком (stale-if-error).
 */
class ContentCacheManager(
    private val dao: ApiCacheDao,
    private val maxMemoryEntries: Int = 120
) {
    private data class MemoryEntry(
        val value: Any,
        val createdAt: Long,
        val expiresAt: Long
    )

    private val l1Cache: MutableMap<String, MemoryEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, MemoryEntry>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MemoryEntry>?): Boolean =
                size > maxMemoryEntries
        }
    )

    val cacheStats: Flow<CacheStats> = dao.observeStats().map { tuple ->
        CacheStats(
            totalEntries = tuple.totalEntries,
            memoryEntries = l1Cache.size,
            totalHits = tuple.totalHits,
            estimatedBytes = tuple.totalBytes
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> getOrFetch(
        cacheKey: String,
        provider: String,
        endpointType: String,
        ttlMs: Long,
        adapter: JsonAdapter<T>,
        forceRefresh: Boolean = false,
        fetcher: suspend () -> T
    ): CachedValue<T> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            // 1. Проверка L1 (RAM LRU)
            val mem = l1Cache[cacheKey]
            if (mem != null && mem.expiresAt > now) {
                dao.incrementHit(cacheKey)
                return@withContext CachedValue(
                    value = mem.value as T,
                    fromCache = true,
                    ageSeconds = ((now - mem.createdAt) / 1000L).coerceAtLeast(0L)
                )
            }

            // 2. Проверка L2 (Room SQLite)
            val disk = dao.getByKey(cacheKey)
            if (disk != null && disk.expiresAt > now) {
                val parsed = runCatching { adapter.fromJson(disk.payloadJson) }.getOrNull()
                if (parsed != null) {
                    l1Cache[cacheKey] = MemoryEntry(parsed, disk.createdAt, disk.expiresAt)
                    dao.incrementHit(cacheKey)
                    return@withContext CachedValue(
                        value = parsed,
                        fromCache = true,
                        ageSeconds = ((now - disk.createdAt) / 1000L).coerceAtLeast(0L)
                    )
                }
            }
        }

        // 3. Запрос к сети с откатом на устаревший кэш (stale-if-error) при сбое
        try {
            val fresh = fetcher()
            val json = adapter.toJson(fresh)
            val expires = now + ttlMs
            l1Cache[cacheKey] = MemoryEntry(fresh, now, expires)
            dao.put(
                ApiCacheEntity(
                    cacheKey = cacheKey,
                    provider = provider,
                    endpointType = endpointType,
                    payloadJson = json,
                    sizeBytes = json.toByteArray(Charsets.UTF_8).size,
                    hitCount = 0,
                    createdAt = now,
                    expiresAt = expires
                )
            )
            CachedValue(value = fresh, fromCache = false, ageSeconds = 0L)
        } catch (networkError: Exception) {
            val stale = dao.getByKey(cacheKey)
            if (stale != null) {
                val parsed = runCatching { adapter.fromJson(stale.payloadJson) }.getOrNull()
                if (parsed != null) {
                    dao.incrementHit(cacheKey)
                    return@withContext CachedValue(
                        value = parsed,
                        fromCache = true,
                        isStaleFallback = true,
                        ageSeconds = ((now - stale.createdAt) / 1000L).coerceAtLeast(0L)
                    )
                }
            }
            throw networkError
        }
    }

    suspend fun pruneExpired(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        synchronized(l1Cache) {
            l1Cache.entries.removeAll { it.value.expiresAt < now }
        }
        dao.pruneExpired(now)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        l1Cache.clear()
        dao.clearAll()
    }

    suspend fun clearProvider(provider: String) = withContext(Dispatchers.IO) {
        synchronized(l1Cache) {
            l1Cache.entries.removeAll { it.key.startsWith(provider, ignoreCase = true) }
        }
        dao.clearByProvider(provider)
    }

    companion object {
        const val TTL_SEARCH_MS = 10L * 60L * 1000L      // 10 минут
        const val TTL_VERSIONS_MS = 30L * 60L * 1000L    // 30 минут
        const val TTL_PROJECT_MS = 2L * 60L * 60L * 1000L // 2 часа
    }
}
