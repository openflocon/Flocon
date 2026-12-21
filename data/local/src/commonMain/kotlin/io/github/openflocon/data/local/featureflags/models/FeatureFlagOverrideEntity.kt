package io.github.openflocon.data.local.featureflags.models

import androidx.room.Entity
import androidx.room.ForeignKey
import io.github.openflocon.data.local.device.datasource.model.DeviceAppEntity

/**
 * An override of a device / app, kept across the app sessions (like the network mocks)
 */
@Entity(
    primaryKeys = ["deviceId", "packageName", "provider", "name"],
    foreignKeys = [
        ForeignKey(
            entity = DeviceAppEntity::class,
            parentColumns = ["deviceId", "packageName"],
            childColumns = ["deviceId", "packageName"],
            onDelete = ForeignKey.CASCADE
        )
    ],
)
data class FeatureFlagOverrideEntity(
    val deviceId: String,
    val packageName: String,
    val provider: String,
    val name: String,
    val variant: String,
    val payload: String?, // raw, never rewritten
)
