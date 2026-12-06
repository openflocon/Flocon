package io.github.openflocon.flocondesktop.features.proxy

import io.github.openflocon.domain.proxy.models.ProxyStateDomainModel
import io.github.openflocon.domain.proxy.repository.ProxyRepository
import io.github.openflocon.flocondesktop.core.data.settings.datasource.local.SettingsDataSource
import io.github.openflocon.flocondesktop.telemetry.TelemetryManager
import io.github.openflocon.flocondesktop.telemetry.TelemetrySetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

internal class ProxyRepositoryImpl(
    private val proxyManager: ProxyManager,
    private val settingsDataSource: SettingsDataSource,
    private val telemetryManager: TelemetryManager,
) : ProxyRepository {

    private val enabledMutex = Mutex()

    override val state: Flow<ProxyStateDomainModel> = proxyManager.state

    override val isEnabled: Flow<Boolean> = settingsDataSource.proxyEnabled

    override suspend fun setEnabled(enabled: Boolean) {
        enabledMutex.withLock {
            if (isEnabled.first() != enabled) {
                settingsDataSource.setProxyEnabled(enabled)
                telemetryManager.settingChanged(TelemetrySetting.ProxyEnabled, enabled)
            }
        }
    }

    // the desktop websocket is TLS, with a self-signed certificate the proxy accepts
    override suspend fun start(websocketPort: Int, languageTag: String?) {
        proxyManager.start(
            floconWebsocketUrl = "wss://127.0.0.1:$websocketPort/",
            // the language asked to Flocon, else the one of the computer: the certificate page follows it
            locale = languageTag ?: Locale.getDefault().toLanguageTag(),
        )
    }

    override suspend fun stop() {
        proxyManager.stop()
    }

    override suspend fun retry() {
        proxyManager.retry()
    }
}
