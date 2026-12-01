package io.github.openflocon.domain.proxy.usecase

import io.github.openflocon.domain.proxy.repository.ProxyRepository

/** Starts the proxy again, e.g. once Node.js is installed after a failed start. */
class RetryProxyUseCase(
    private val proxyRepository: ProxyRepository,
) {
    suspend operator fun invoke() {
        proxyRepository.retry()
    }
}
