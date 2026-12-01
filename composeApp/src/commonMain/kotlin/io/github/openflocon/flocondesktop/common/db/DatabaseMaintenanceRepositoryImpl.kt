package io.github.openflocon.flocondesktop.common.db

import androidx.room.useWriterConnection
import io.github.openflocon.data.local.maintenance.dao.DatabaseMaintenanceDao
import io.github.openflocon.domain.common.DispatcherProvider
import io.github.openflocon.domain.maintenance.repository.DatabaseMaintenanceRepository
import io.github.openflocon.domain.models.maintenance.AutoPurgeInterval
import io.github.openflocon.flocondesktop.core.data.settings.datasource.local.SettingsDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

internal class DatabaseMaintenanceRepositoryImpl(
    private val database: AppDatabase,
    private val dao: DatabaseMaintenanceDao,
    private val dispatcherProvider: DispatcherProvider,
    private val settingsDataSource: SettingsDataSource,
    private val databaseFile: DatabaseFile,
) : DatabaseMaintenanceRepository {

    override suspend fun getDatabaseSizeBytes(): Long = withContext(dispatcherProvider.data) {
        val db = databaseFile.file
        // in WAL mode, part of the data lives in the -wal file until the next checkpoint
        listOf(db, File(db.path + "-wal"), File(db.path + "-shm"))
            .filter { it.exists() }
            .sumOf { it.length() }
    }

    override suspend fun purgeDataBefore(beforeTimestampMs: Long): Unit = withContext(dispatcherProvider.data) {
        // the deletes go through the dao so the observed queries are invalidated
        dao.purgeNetworkCalls(beforeTimestampMs)
        dao.purgeAnalytics(beforeTimestampMs)
        dao.purgeImages(beforeTimestampMs)
        dao.purgeAccessibilityEvents(beforeTimestampMs)
        dao.purgeWebViewEvents(beforeTimestampMs)
        dao.purgeCrashReports(beforeTimestampMs)
        dao.purgeDatabaseQueryLogs(beforeTimestampMs)
        dao.purgeTableItems(beforeTimestampMs)
        dao.purgeTimelineLogs(beforeTimestampMs)

        // deleted rows keep their space in the file until the database is compacted
        database.useWriterConnection { transactor ->
            transactor.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() }
            // VACUUM rewrites the whole file (and as much again in the WAL) while the screens keep reading it:
            // only worth it when the purge freed a real part of the file
            val pageCount = transactor.usePrepared("PRAGMA page_count") {
                it.step()
                it.getLong(0)
            }
            val freePages = transactor.usePrepared("PRAGMA freelist_count") {
                it.step()
                it.getLong(0)
            }
            if (freePages > 0 && freePages * VACUUM_MIN_FREE_RATIO_DIVISOR >= pageCount) {
                transactor.usePrepared("VACUUM") { it.step() }
            }
        }
    }

    override val autoPurgeInterval: Flow<AutoPurgeInterval> = settingsDataSource.autoPurgeDays
        .map { AutoPurgeInterval.fromDays(it) }

    override suspend fun setAutoPurgeInterval(interval: AutoPurgeInterval) {
        settingsDataSource.setAutoPurgeDays(interval.days)
    }

    private companion object {
        // compacts when at least 1/10 of the file is free
        const val VACUUM_MIN_FREE_RATIO_DIVISOR = 10L
    }
}
