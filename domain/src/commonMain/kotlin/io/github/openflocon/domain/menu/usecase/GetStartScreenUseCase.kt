package io.github.openflocon.domain.menu.usecase

import io.github.openflocon.domain.menu.repository.MenuPreferencesRepository

class GetStartScreenUseCase(
    private val menuPreferencesRepository: MenuPreferencesRepository,
) {
    operator fun invoke(): String? = menuPreferencesRepository.getStartScreen()
        ?.takeIf { it !in menuPreferencesRepository.getHiddenItems() }
}
