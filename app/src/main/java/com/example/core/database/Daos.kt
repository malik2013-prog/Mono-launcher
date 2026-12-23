package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InstanceDao {
    @Query("SELECT * FROM instances ORDER BY isSelected DESC, lastPlayedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<InstanceEntity>>

    @Query("SELECT * FROM instances WHERE isSelected = 1 LIMIT 1")
    fun observeSelected(): Flow<InstanceEntity?>

    @Query("SELECT * FROM instances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstanceEntity?

    @Query("UPDATE instances SET isSelected = 0")
    suspend fun clearSelection()

    @Query("UPDATE instances SET isSelected = 1 WHERE id = :id")
    suspend fun markSelected(id: String)

    @Transaction
    suspend fun selectInstance(id: String) {
        clearSelection()
        markSelected(id)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(instance: InstanceEntity)

    @Update
    suspend fun update(instance: InstanceEntity)

    @Query("DELETE FROM instances WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM instances")
    suspend fun count(): Int
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("UPDATE accounts SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE accounts SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: String)

    @Transaction
    suspend fun setActive(id: String) {
        clearActive()
        markActive(id)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int
}

@Dao
interface ContentDao {
    @Query("SELECT * FROM installed_content WHERE instanceId = :instanceId ORDER BY installedAt DESC")
    fun observeForInstance(instanceId: String): Flow<List<InstalledContentEntity>>

    @Query("SELECT * FROM installed_content")
    fun observeAll(): Flow<List<InstalledContentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(content: InstalledContentEntity)

    @Query("UPDATE installed_content SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM installed_content WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM installed_content WHERE instanceId = :instanceId")
    suspend fun countForInstance(instanceId: String): Int
}

@Dao
interface ControlLayoutDao {
    @Query("SELECT * FROM control_layouts ORDER BY isActive DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ControlLayoutEntity>>

    @Query("UPDATE control_layouts SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE control_layouts SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: String)

    @Transaction
    suspend fun setActive(id: String) {
        clearActive()
        markActive(id)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layout: ControlLayoutEntity)

    @Query("DELETE FROM control_layouts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM control_layouts")
    suspend fun count(): Int
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM launcher_settings WHERE id = 1 LIMIT 1")
    fun observe(): Flow<LauncherSettingsEntity?>

    @Query("SELECT * FROM launcher_settings WHERE id = 1 LIMIT 1")
    suspend fun get(): LauncherSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: LauncherSettingsEntity)
}

data class ApiCacheStatsTuple(
    val totalEntries: Int,
    val totalHits: Int,
    val totalBytes: Long
)

@Dao
interface ApiCacheDao {
    @Query("SELECT * FROM api_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getByKey(key: String): ApiCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: ApiCacheEntity)

    @Query("UPDATE api_cache SET hitCount = hitCount + 1 WHERE cacheKey = :key")
    suspend fun incrementHit(key: String)

    @Query("DELETE FROM api_cache WHERE expiresAt < :now")
    suspend fun pruneExpired(now: Long): Int

    @Query("DELETE FROM api_cache WHERE provider = :provider")
    suspend fun clearByProvider(provider: String)

    @Query("DELETE FROM api_cache")
    suspend fun clearAll()

    @Query(
        "SELECT COUNT(*) AS totalEntries, " +
            "COALESCE(SUM(hitCount), 0) AS totalHits, " +
            "COALESCE(SUM(sizeBytes), 0) AS totalBytes " +
            "FROM api_cache"
    )
    fun observeStats(): Flow<ApiCacheStatsTuple>
}

