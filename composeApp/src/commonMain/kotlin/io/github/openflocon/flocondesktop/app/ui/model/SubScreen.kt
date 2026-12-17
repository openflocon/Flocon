package io.github.openflocon.flocondesktop.app.ui.model

import androidx.compose.runtime.Immutable

@Immutable
sealed interface SubScreen {
    data object Dashboard : SubScreen

    // TODO group network, grpc, networkImages
    data object Network : SubScreen
    data object Images : SubScreen // network images

    // storage
    data object Database : SubScreen
    data object Files : SubScreen // device files (context.cache, context.files)
    data object SharedPreferences : SubScreen

    data object Analytics : SubScreen

    data object FeatureFlags : SubScreen

    data object Accessibility : SubScreen

    data object Tables : SubScreen

    data object Settings : SubScreen

    data object Deeplinks : SubScreen
    data object AdbCommander : SubScreen
    data object CrashReporter : SubScreen
    data object Timeline : SubScreen
    data object WebView : SubScreen
}

val SubScreen.id: String
    get() {
        return javaClass.simpleName
    }

val allSubScreens: List<SubScreen> = listOf(
    SubScreen.Dashboard,
    SubScreen.Network,
    SubScreen.Images,
    SubScreen.Database,
    SubScreen.Files,
    SubScreen.SharedPreferences,
    SubScreen.Analytics,
    SubScreen.FeatureFlags,
    SubScreen.Accessibility,
    SubScreen.Tables,
    SubScreen.Settings,
    SubScreen.Deeplinks,
    SubScreen.AdbCommander,
    SubScreen.CrashReporter,
    SubScreen.Timeline,
    SubScreen.WebView,
)
