@file:OptIn(ExperimentalSettingsApi::class, ExperimentalSerializationApi::class)

package io.github.openflocon.flocondesktop.core.data.settings.datasource.local

import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ObservableSettings
import com.russhwolf.settings.coroutines.toFlowSettings
import io.github.openflocon.domain.Constant
import io.github.openflocon.domain.models.settings.AppLanguageSetting
import io.github.openflocon.domain.models.settings.AppScaleSetting
import io.github.openflocon.domain.models.settings.ServerPortsDomainModel
import io.github.openflocon.domain.models.settings.ThemeSetting
import io.github.openflocon.domain.versions.model.FloconSdk
import io.github.openflocon.flocondesktop.core.data.settings.models.AnalyticsSettingsLocal
import io.github.openflocon.flocondesktop.core.data.settings.models.NetworkSettingsLocal
import io.github.openflocon.flocondesktop.core.data.settings.models.TimelineSettingsLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

expect fun createSettings(): ObservableSettings

internal class SettingsDataSourcePrefs(
    private val applicationScope: CoroutineScope
) : SettingsDataSource {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val settings = createSettings()

    private val flowSettings = settings.toFlowSettings()

    override var networkSettings: NetworkSettingsLocal by NETWORK_SETTINGS.classDelegateOf(NetworkSettingsLocal())
    override val networkSettingsFlow = flowSettings.getStringOrNullFlow(NETWORK_SETTINGS)
        .filterNotNull()
        .mapLatest { json.decodeFromString<NetworkSettingsLocal>(it) }
        .stateIn(networkSettings)

    // both ports live in a single "websocket:http" key so reads and writes are atomic
    override val serverPorts: Flow<ServerPortsDomainModel> = flowSettings.getStringOrNullFlow(SERVER_PORTS)
        .map { parseServerPorts(it) }

    override suspend fun setServerPorts(ports: ServerPortsDomainModel) {
        settings.putString(SERVER_PORTS, "${ports.websocketPort}:${ports.httpPort}")
    }

    override val floconDocumentsPath: Flow<String?> = flowSettings.getStringOrNullFlow(FLOCON_DOCUMENTS_PATH)

    override val adbPath: Flow<String?> = flowSettings.getStringOrNullFlow(ADB_PATH)

    // falls back on the former float multiplier (FONT_SIZE_MULTIPLIER) until a preset is chosen
    override val appScale: StateFlow<AppScaleSetting> = combine(
        flowSettings.getStringOrNullFlow(APP_SCALE),
        flowSettings.getFloatOrNullFlow(FONT_SIZE_MULTIPLIER),
    ) { name, legacyMultiplier ->
        name?.let { AppScaleSetting.entries.firstOrNull { it.name == name } }
            ?: legacyMultiplier?.let { AppScaleSetting.fromLegacyMultiplier(it) }
            ?: AppScaleSetting.DEFAULT
    }.stateIn(AppScaleSetting.DEFAULT)

    override val appLanguage: StateFlow<AppLanguageSetting> = flowSettings
        .getStringOrNullFlow(APP_LANGUAGE)
        .map { name -> AppLanguageSetting.entries.firstOrNull { it.name == name } ?: AppLanguageSetting.DEFAULT }
        .stateIn(AppLanguageSetting.DEFAULT)

    override val theme: StateFlow<ThemeSetting> = flowSettings
        .getStringOrNullFlow(THEME)
        .mapLatest { it.toThemeSetting() }
        .stateIn(ThemeSetting.DEFAULT)

    override val autoPurgeDays: Flow<Int?> = flowSettings.getIntOrNullFlow(AUTO_PURGE_DAYS)

    override suspend fun setAutoPurgeDays(days: Int) {
        settings.putInt(AUTO_PURGE_DAYS, days)
    }

    override val autoMediaCleanupDays: Flow<Int?> = flowSettings.getIntOrNullFlow(AUTO_MEDIA_CLEANUP_DAYS)

    override suspend fun setAutoMediaCleanupDays(days: Int) {
        settings.putInt(AUTO_MEDIA_CLEANUP_DAYS, days)
    }

    override val mascotEnabled: Flow<Boolean> = flowSettings.getBooleanOrNullFlow(MASCOT_ENABLED)
        .mapLatest { it ?: true }

    override suspend fun setMascotEnabled(enabled: Boolean) {
        settings.putBoolean(MASCOT_ENABLED, enabled)
    }

    override val proxyEnabled: Flow<Boolean> = flowSettings.getBooleanOrNullFlow(PROXY_ENABLED)
        .mapLatest { it ?: false }

    override suspend fun setProxyEnabled(enabled: Boolean) {
        settings.putBoolean(PROXY_ENABLED, enabled)
    }

    override val transactionsExpandedByDefault: Flow<Boolean> = flowSettings.getBooleanOrNullFlow(TRANSACTIONS_EXPANDED_BY_DEFAULT)
        .mapLatest { it ?: true }

    override suspend fun setTransactionsExpandedByDefault(expanded: Boolean) {
        settings.putBoolean(TRANSACTIONS_EXPANDED_BY_DEFAULT, expanded)
    }

    private val timelineSettingsMutex = Mutex()

    override val timelineSettings: Flow<TimelineSettingsLocal> = flowSettings.getStringOrNullFlow(TIMELINE_SETTINGS)
        .mapLatest { it.toTimelineSettings() }

    override suspend fun updateTimelineSettings(transform: (TimelineSettingsLocal) -> TimelineSettingsLocal) {
        timelineSettingsMutex.withLock {
            val updated = transform(settings.getStringOrNull(TIMELINE_SETTINGS).toTimelineSettings())
            settings.putString(TIMELINE_SETTINGS, json.encodeToString(TimelineSettingsLocal.serializer(), updated))
        }
    }

    // the defaults when nothing is stored, or when what is stored cannot be read
    private fun String?.toTimelineSettings(): TimelineSettingsLocal = this
        ?.let { runCatching { json.decodeFromString(TimelineSettingsLocal.serializer(), it) }.getOrNull() }
        ?: TimelineSettingsLocal()

    private val analyticsSettingsMutex = Mutex()

    override val analyticsSettings: Flow<AnalyticsSettingsLocal> = flowSettings.getStringOrNullFlow(ANALYTICS_SETTINGS)
        .mapLatest { it.toAnalyticsSettings() }

    override suspend fun updateAnalyticsSettings(transform: (AnalyticsSettingsLocal) -> AnalyticsSettingsLocal) {
        analyticsSettingsMutex.withLock {
            val updated = transform(settings.getStringOrNull(ANALYTICS_SETTINGS).toAnalyticsSettings())
            settings.putString(ANALYTICS_SETTINGS, json.encodeToString(AnalyticsSettingsLocal.serializer(), updated))
        }
    }

    // the defaults when nothing is stored, or when what is stored cannot be read
    private fun String?.toAnalyticsSettings(): AnalyticsSettingsLocal = this
        ?.let { runCatching { json.decodeFromString(AnalyticsSettingsLocal.serializer(), it) }.getOrNull() }
        ?: AnalyticsSettingsLocal()

    override val pinnedMenuItems: Flow<List<String>> = flowSettings.getStringOrNullFlow(PINNED_MENU_ITEMS)
        .mapLatest { it.toIdList() }

    override val collapsedMenuSections: Flow<Set<String>> = flowSettings.getStringOrNullFlow(COLLAPSED_MENU_SECTIONS)
        .mapLatest { it.toIdList().toSet() }

    override val startScreen: Flow<String?> = flowSettings.getStringOrNullFlow(START_SCREEN)

    override fun getStartScreen(): String? = settings.getStringOrNull(START_SCREEN)

    override fun getHiddenMenuItems(): Set<String> = settings.getStringOrNull(HIDDEN_MENU_ITEMS).toIdList().toSet()

    override suspend fun setStartScreen(screenId: String?) {
        if (screenId == null) {
            settings.remove(START_SCREEN)
        } else {
            settings.putString(START_SCREEN, screenId)
        }
    }

    override val hiddenMenuItems: Flow<Set<String>> = flowSettings.getStringOrNullFlow(HIDDEN_MENU_ITEMS)
        .mapLatest { it.toIdList().toSet() }

    override suspend fun setHiddenMenuItems(items: Set<String>) {
        settings.putString(HIDDEN_MENU_ITEMS, items.joinToString(ID_SEPARATOR))
    }

    override suspend fun setPinnedMenuItems(items: List<String>) {
        settings.putString(PINNED_MENU_ITEMS, items.joinToString(ID_SEPARATOR))
    }

    override suspend fun setCollapsedMenuSections(sections: Set<String>) {
        settings.putString(COLLAPSED_MENU_SECTIONS, sections.joinToString(ID_SEPARATOR))
    }

    private fun String?.toIdList(): List<String> = this
        ?.split(ID_SEPARATOR)
        ?.filter { it.isNotEmpty() }
        .orEmpty()

    override fun getAdbPath(): String? = settings.getStringOrNull(ADB_PATH)

    override suspend fun setAdbPath(path: String) {
        settings.putString(ADB_PATH, path)
    }

    override fun getFloconDocumentsPath(): String? = settings.getStringOrNull(FLOCON_DOCUMENTS_PATH)

    override suspend fun setFloconDocumentsPath(path: String) {
        settings.putString(FLOCON_DOCUMENTS_PATH, path)
    }

    override suspend fun setAppLanguage(value: AppLanguageSetting) {
        settings.putString(APP_LANGUAGE, value.name)
    }

    override suspend fun setAppScale(value: AppScaleSetting) {
        settings.putString(APP_SCALE, value.name)
    }

    override suspend fun setTheme(value: ThemeSetting) {
        settings.putString(THEME, value.name)
    }

    override fun getDismissedDesktopVersion(): String? = settings.getStringOrNull(DISMISSED_DESKTOP_VERSION)

    override suspend fun setDismissedDesktopVersion(version: String) {
        settings.putString(DISMISSED_DESKTOP_VERSION, version)
    }

    override fun dismissedClientVersionFlow(sdk: FloconSdk): Flow<String?> = flowSettings.getStringOrNullFlow(dismissedClientVersionKey(sdk))

    override fun getDismissedClientVersion(sdk: FloconSdk): String? = settings.getStringOrNull(dismissedClientVersionKey(sdk))

    override suspend fun setDismissedClientVersion(sdk: FloconSdk, version: String) {
        settings.putString(dismissedClientVersionKey(sdk), version)
    }

    override fun getLastSeenReleaseNotesVersion(): String? = settings.getStringOrNull(LAST_SEEN_RELEASE_NOTES_VERSION)

    override suspend fun setLastSeenReleaseNotesVersion(version: String) {
        settings.putString(LAST_SEEN_RELEASE_NOTES_VERSION, version)
    }

    private fun String?.toThemeSetting(): ThemeSetting = this
        ?.let { name -> ThemeSetting.entries.firstOrNull { it.name == name } }
        ?: ThemeSetting.DEFAULT

    private fun <T> Flow<T>.stateIn(default: T) = stateIn(
        scope = applicationScope,
        started = SharingStarted.Lazily,
        initialValue = default
    )

    private inner class ClassDelegate<T>(
        private val key: String,
        private val default: T,
        private val serializer: KSerializer<T>
    ) : ReadWriteProperty<SettingsDataSourcePrefs, T?> {

        override fun getValue(thisRef: SettingsDataSourcePrefs, property: KProperty<*>): T = thisRef.settings.getStringOrNull(key)
            ?.let { json.decodeFromString(serializer, it) }
            ?: default

        override fun setValue(thisRef: SettingsDataSourcePrefs, property: KProperty<*>, value: T?) {
            thisRef.settings
                .putString(key = key, value = json.encodeToString(serializer, value ?: return))
        }
    }

    private inline fun <reified T : Any> String.classDelegateOf(default: T): ClassDelegate<T> = ClassDelegate(
        key = this,
        default = default,
        serializer = serializer<T>()
    )

    companion object {
        private const val ADB_PATH = "adb_path"
        internal const val SERVER_PORTS = "server_ports"

        // the defaults when nothing is stored, or when what is stored cannot be read
        internal fun parseServerPorts(raw: String?): ServerPortsDomainModel {
            val parts = raw?.split(":")
            val websocketPort = parts?.getOrNull(0)?.toIntOrNull()
            val httpPort = parts?.getOrNull(1)?.toIntOrNull()
            return if (websocketPort != null && httpPort != null) {
                ServerPortsDomainModel(websocketPort = websocketPort, httpPort = httpPort)
            } else {
                ServerPortsDomainModel(
                    websocketPort = Constant.SERVER_WEBSOCKET_PORT,
                    httpPort = Constant.SERVER_HTTP_PORT,
                )
            }
        }
        private const val FLOCON_DOCUMENTS_PATH = "flocon_documents_path"
        private const val APP_SCALE = "app_scale"
        private const val APP_LANGUAGE = "app_language"
        private const val FONT_SIZE_MULTIPLIER = "font_size_multiplier" // former setting, read for the migration
        private const val THEME = "theme"
        private const val MASCOT_ENABLED = "mascot_enabled"
        private const val PROXY_ENABLED = "proxy_enabled"
        private const val TRANSACTIONS_EXPANDED_BY_DEFAULT = "transactions_expanded_by_default"
        private const val AUTO_PURGE_DAYS = "auto_purge_days"
        private const val AUTO_MEDIA_CLEANUP_DAYS = "auto_media_cleanup_days"
        private const val TIMELINE_SETTINGS = "timeline_settings"
        private const val ANALYTICS_SETTINGS = "analytics_settings"
        private const val DISMISSED_DESKTOP_VERSION = "dismissed_desktop_version"
        private const val DISMISSED_CLIENT_VERSION = "dismissed_client_version"

        // Kotlin keeps the key it had when there was only one dismissed version
        private fun dismissedClientVersionKey(sdk: FloconSdk) = when (sdk) {
            FloconSdk.Kotlin -> DISMISSED_CLIENT_VERSION
            else -> "${DISMISSED_CLIENT_VERSION}_${sdk.sdkName}"
        }
        private const val LAST_SEEN_RELEASE_NOTES_VERSION = "last_seen_release_notes_version"

        private const val NETWORK_SETTINGS = "network_settings"

        private const val PINNED_MENU_ITEMS = "pinned_menu_items"
        private const val COLLAPSED_MENU_SECTIONS = "collapsed_menu_sections"
        private const val HIDDEN_MENU_ITEMS = "hidden_menu_items"
        private const val START_SCREEN = "start_screen"
        private const val ID_SEPARATOR = ","
    }
}
