package io.github.openflocon.flocondesktop.common.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.openflocon.data.local.accessibility.dao.AccessibilityEventDao
import io.github.openflocon.data.local.accessibility.models.AccessibilityEventEntity
import io.github.openflocon.data.local.adb.dao.AdbDevicesDao
import io.github.openflocon.data.local.adb.model.DeviceWithSerialEntity
import io.github.openflocon.data.local.adbcommander.dao.AdbCommanderDao
import io.github.openflocon.data.local.adbcommander.models.AdbCommandHistoryEntity
import io.github.openflocon.data.local.adbcommander.models.AdbFlowEntity
import io.github.openflocon.data.local.adbcommander.models.AdbFlowStepEntity
import io.github.openflocon.data.local.adbcommander.models.AdbSavedCommandEntity
import io.github.openflocon.data.local.analytics.dao.FloconAnalyticsDao
import io.github.openflocon.data.local.analytics.models.AnalyticsItemEntity
import io.github.openflocon.data.local.crashreporter.dao.CrashReportDao
import io.github.openflocon.data.local.crashreporter.models.CrashReportEntity
import io.github.openflocon.data.local.dashboard.dao.FloconDashboardDao
import io.github.openflocon.data.local.dashboard.models.DashboardContainerEntity
import io.github.openflocon.data.local.dashboard.models.DashboardElementEntity
import io.github.openflocon.data.local.dashboard.models.DashboardEntity
import io.github.openflocon.data.local.database.dao.DatabaseQueryLogDao
import io.github.openflocon.data.local.database.dao.QueryDao
import io.github.openflocon.data.local.database.dao.TablesDao
import io.github.openflocon.data.local.database.models.DatabaseQueryLogEntity
import io.github.openflocon.data.local.database.models.DatabaseTableEntity
import io.github.openflocon.data.local.database.models.FavoriteQueryEntity
import io.github.openflocon.data.local.database.models.SuccessQueryEntity
import io.github.openflocon.data.local.deeplink.ModeConverter
import io.github.openflocon.data.local.deeplink.dao.FloconDeeplinkDao
import io.github.openflocon.data.local.deeplink.dao.FloconDeeplinkVariableDao
import io.github.openflocon.data.local.deeplink.models.DeeplinkEntity
import io.github.openflocon.data.local.deeplink.models.DeeplinkVariableEntity
import io.github.openflocon.data.local.device.datasource.dao.DevicesDao
import io.github.openflocon.data.local.device.datasource.model.DeviceAppEntity
import io.github.openflocon.data.local.device.datasource.model.DeviceEntity
import io.github.openflocon.data.local.featureflags.dao.FeatureFlagDao
import io.github.openflocon.data.local.featureflags.dao.FeatureFlagOverrideDao
import io.github.openflocon.data.local.featureflags.models.FeatureFlagEntity
import io.github.openflocon.data.local.featureflags.models.FeatureFlagOverrideEntity
import io.github.openflocon.data.local.files.dao.FloconFileDao
import io.github.openflocon.data.local.files.models.FileEntity
import io.github.openflocon.data.local.files.models.FileOptionsEntity
import io.github.openflocon.data.local.images.dao.FloconImageDao
import io.github.openflocon.data.local.images.models.DeviceImageEntity
import io.github.openflocon.data.local.maintenance.dao.DatabaseMaintenanceDao
import io.github.openflocon.data.local.network.dao.FloconNetworkDao
import io.github.openflocon.data.local.network.dao.NetworkBadQualityConfigDao
import io.github.openflocon.data.local.network.dao.NetworkFilterDao
import io.github.openflocon.data.local.network.dao.NetworkMocksDao
import io.github.openflocon.data.local.network.dao.NetworkSettingsDao
import io.github.openflocon.data.local.network.models.FloconNetworkCallEntity
import io.github.openflocon.data.local.network.models.NetworkFilterEntity
import io.github.openflocon.data.local.network.models.NetworkSettingsEntity
import io.github.openflocon.data.local.network.models.badquality.BadQualityConfigEntity
import io.github.openflocon.data.local.network.models.mock.MockNetworkEntity
import io.github.openflocon.data.local.table.dao.FloconTableDao
import io.github.openflocon.data.local.table.models.TableEntity
import io.github.openflocon.data.local.table.models.TableItemEntity
import io.github.openflocon.data.local.timeline.dao.TimelineDao
import io.github.openflocon.data.local.timelinelog.dao.TimelineLogDao
import io.github.openflocon.data.local.timelinelog.models.TimelineLogEntity
import io.github.openflocon.data.local.webview.dao.WebViewEventDao
import io.github.openflocon.data.local.webview.models.WebViewEventEntity
import io.github.openflocon.flocondesktop.common.db.converters.DashboardConverters
import io.github.openflocon.flocondesktop.common.db.converters.ListStringsConverters
import io.github.openflocon.flocondesktop.common.db.converters.MapStringsConverters
import kotlinx.coroutines.Dispatchers
import java.io.File

@Database(
    version = 96,
    entities = [
        FloconNetworkCallEntity::class,
        FileEntity::class,
        FileOptionsEntity::class,
        DashboardEntity::class,
        DashboardContainerEntity::class,
        DashboardElementEntity::class,
        TableEntity::class,
        TableItemEntity::class,
        DeviceImageEntity::class,
        SuccessQueryEntity::class,
        FavoriteQueryEntity::class,
        DeeplinkEntity::class,
        DeeplinkVariableEntity::class,
        AnalyticsItemEntity::class,
        FeatureFlagEntity::class,
        FeatureFlagOverrideEntity::class,
        AccessibilityEventEntity::class,
        NetworkFilterEntity::class,
        NetworkSettingsEntity::class,
        MockNetworkEntity::class,
        DeviceWithSerialEntity::class,
        BadQualityConfigEntity::class,
        DeviceEntity::class,
        DeviceAppEntity::class,
        DatabaseTableEntity::class,
        CrashReportEntity::class,
        DatabaseQueryLogEntity::class,
        AdbSavedCommandEntity::class,
        AdbCommandHistoryEntity::class,
        AdbFlowEntity::class,
        AdbFlowStepEntity::class,
        WebViewEventEntity::class,
        TimelineLogEntity::class,
    ]
)
@TypeConverters(
    DashboardConverters::class,
    MapStringsConverters::class,
    ListStringsConverters::class,
    ModeConverter::class
)
abstract class AppDatabase : RoomDatabase() {
    abstract val networkDao: FloconNetworkDao
    abstract val networkSettingsDao: NetworkSettingsDao
    abstract val fileDao: FloconFileDao
    abstract val dashboardDao: FloconDashboardDao
    abstract val tableDao: FloconTableDao
    abstract val imageDao: FloconImageDao
    abstract val queryDao: QueryDao
    abstract val deeplinkDao: FloconDeeplinkDao
    abstract val deeplinkVariableDao: FloconDeeplinkVariableDao
    abstract val analyticsDao: FloconAnalyticsDao
    abstract val featureFlagDao: FeatureFlagDao
    abstract val featureFlagOverrideDao: FeatureFlagOverrideDao
    abstract val accessibilityEventDao: AccessibilityEventDao
    abstract val networkFilterDao: NetworkFilterDao
    abstract val networkMocksDao: NetworkMocksDao
    abstract val adbDevicesDao: AdbDevicesDao
    abstract val networkBadQualityConfigDao: NetworkBadQualityConfigDao
    abstract val devicesDao: DevicesDao
    abstract val tablesDao: TablesDao
    abstract val crashReportDao: CrashReportDao
    abstract val databaseQueryLogDao: DatabaseQueryLogDao
    abstract val adbCommanderDao: AdbCommanderDao
    abstract val timelineDao: TimelineDao
    abstract val webViewEventDao: WebViewEventDao
    abstract val timelineLogDao: TimelineLogDao
    abstract val maintenanceDao: DatabaseMaintenanceDao
}

fun getRoomDatabase(file: File = getDatabaseFile()): AppDatabase = getDatabaseBuilder(file)
    .fallbackToDestructiveMigration(dropAllTables = true)
    .setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(Dispatchers.IO)
    .build()
    .also { database ->
        // closing the database checkpoints the WAL into the main file, so the -wal file does not stay on the disk
        Runtime.getRuntime().addShutdownHook(
            Thread { runCatching { database.close() } },
        )
    }

expect fun getDatabaseBuilder(file: File): RoomDatabase.Builder<AppDatabase>

/** The SQLite file of the Flocon database. */
expect fun getDatabaseFile(): File

/** The SQLite file the app opens, provided by Koin: [getDatabaseFile], or [getMockDatabaseFile] in mock mode. */
data class DatabaseFile(val file: File)

/** The SQLite file used in mock mode (`--mock=<name>`), wiped at each mock launch. */
expect fun getMockDatabaseFile(): File
