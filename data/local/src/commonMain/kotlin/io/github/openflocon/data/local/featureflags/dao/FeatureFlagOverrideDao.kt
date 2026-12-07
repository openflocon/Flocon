package io.github.openflocon.data.local.featureflags.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.openflocon.data.local.featureflags.models.FeatureFlagOverrideEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FeatureFlagOverrideDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FeatureFlagOverrideEntity)

    @Query(
        """
        DELETE FROM FeatureFlagOverrideEntity
        WHERE deviceId = :deviceId
        AND packageName = :packageName
        AND provider = :provider
        AND name = :name
    """,
    )
    suspend fun delete(
        deviceId: String,
        packageName: String,
        provider: String,
        name: String,
    )

    @Query(
        """
        SELECT *
        FROM FeatureFlagOverrideEntity
        WHERE deviceId = :deviceId
        AND packageName = :packageName
        ORDER BY provider ASC, name ASC
    """,
    )
    fun observe(
        deviceId: String,
        packageName: String,
    ): Flow<List<FeatureFlagOverrideEntity>>

    @Query(
        """
        SELECT *
        FROM FeatureFlagOverrideEntity
        WHERE deviceId = :deviceId
        AND packageName = :packageName
        ORDER BY provider ASC, name ASC
    """,
    )
    suspend fun getAll(
        deviceId: String,
        packageName: String,
    ): List<FeatureFlagOverrideEntity>
}
