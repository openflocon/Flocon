@file:OptIn(ExperimentalDeferredTransitionApi::class)

package io.github.openflocon.navigation.scene

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.ExperimentalDeferredTransitionApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.sharp.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.MetadataScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.get
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import io.github.openflocon.library.designsystem.FloconTheme
import io.github.openflocon.library.designsystem.components.FloconIcon
import io.github.openflocon.library.designsystem.components.FloconIconTonalButton
import io.github.openflocon.library.designsystem.components.escape.EscapeHandler
import io.github.openflocon.library.designsystem.components.floconIsland
import io.github.openflocon.navigation.FloconRoute
import io.github.openflocon.navigation.MainFloconNavigationState
import io.github.openflocon.navigation.PanelRoute
import io.github.openflocon.navigation.mascot.mascotPlatform
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

@Immutable
data class PanelScene(
    override val key: Any,
    private val allEntries: List<NavEntry<FloconRoute>>,
    private val properties: PaneProperties,
    private val onBack: () -> Unit
) : Scene<FloconRoute>,
    KoinComponent {

    private val navigationState: MainFloconNavigationState by inject()
    private val pinRegistry: PanelPinRegistry? by lazy { getKoin().getOrNull<PanelPinRegistry>() }

    private val mainEntry = allEntries.last { !it.metadata.contains(PanelKey) }
    private val panelEntry = allEntries.last { it.metadata.contains(PanelKey) }

    override val previousEntries: List<NavEntry<FloconRoute>> =
        allEntries.filter { it.metadata.contains(PanelKey) }
            .dropLast(1)

    override val entries: List<NavEntry<FloconRoute>> = listOfNotNull(mainEntry, panelEntry)

    enum class States {
        IDLE,
        ENTER,
        EXIT
    }

    override val content: @Composable (() -> Unit) = {
        val scope = rememberCoroutineScope()
        // a panel opened from a group (the timeline) is pinned by the group, wherever its entry is declared
        val groupOnPin = remember(panelEntry.contentKey) {
            val group = (navigationState.stack.lastOrNull { it is PanelRoute } as? PanelRoute)?.pinGroup
            group?.let { pinRegistry?.onPinFor(it) }
        }
        val onPin = groupOnPin ?: properties.onPinHandler?.invoke()
        val pinnable = remember(onPin) { onPin != null }
        val isPinned by onPin?.isPinned
            ?.collectAsStateWithLifecycle()
            ?: mutableStateOf(false)
        val transitionState = remember { MutableTransitionState(States.IDLE to isPinned) }
        val transition = rememberTransition(transitionState)

        LaunchedEffect(isPinned) {
            transitionState.targetState = States.ENTER to isPinned
        }

        LaunchedEffect(transitionState.currentState) {
            if (transitionState.currentState.first == States.EXIT) {
                onBack()
            }
        }

        fun close() {
            transitionState.targetState = States.EXIT to false
        }

        EscapeHandler {
            close()
            true
        }

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier.matchParentSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    mainEntry.Content()
                }
                transition.AnimatedVisibility(
                    visible = { (state, pinned) ->
                        pinned && when (state) {
                            States.EXIT,
                            States.IDLE -> false

                            States.ENTER -> true
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(PANEL_WIDTH + FloconTheme.spacing.medium)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.TopEnd)
            ) {
                Row {
                    transition.AnimatedVisibility(
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        visible = { (state, pinned) ->
                            !pinned && when (state) {
                                States.EXIT,
                                States.IDLE -> false

                                States.ENTER -> true
                            }
                        }
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(FloconTheme.spacing.small),
                            modifier = Modifier.padding(FloconTheme.spacing.small),
                            content = {
                                FloconIconTonalButton(
                                    onClick = ::close
                                ) {
                                    FloconIcon(
                                        Icons.Outlined.Close
                                    )
                                }
                                if (pinnable) {
                                    FloconIconTonalButton(
                                        onClick = { scope.launch { onPin?.onPin(true) } }
                                    ) {
                                        FloconIcon(
                                            Icons.Sharp.PushPin
                                        )
                                    }
                                }
                            }
                        )
                    }
                    transition.AnimatedVisibility(
                        enter = slideInHorizontally { it },
                        exit = slideOutHorizontally { it },
                        visible = { (state, pinned) ->
                            when (state) {
                                States.EXIT,
                                States.IDLE -> false

                                States.ENTER -> true
                            }
                        },
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        val colors = FloconTheme.colors
                        val islandColor by animateColorAsState(
                            targetValue = if (transitionState.targetState.second) {
                                colors.islandSidebar
                            } else {
                                colors.islandSidebar.copy(alpha = 1f)
                            },
                            animationSpec = tween(500)
                        )

                        // keyed by contentKey: nav entries are recreated on each change, so a fast A -> B -> A would
                        // otherwise compose A twice (fading out + fading in) with the same saveable state key
                        val panelEntries = remember { mutableMapOf<Any, NavEntry<FloconRoute>>() }
                        panelEntries[panelEntry.contentKey] = panelEntry

                        Crossfade(
                            targetState = panelEntry.contentKey,
                            animationSpec = tween(500),
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(PANEL_WIDTH)
                                .floconIsland(islandColor)
                                // the panel floats over the screen: its empty areas must not click through.
                                // Not `clickable`: it is focusable and takes the focus back from a SelectionContainer inside the panel, so Cmd+C stops copying
                                .pointerInput(Unit) {}
                                .mascotPlatform(predicate = { transitionState.currentState.second })
                        ) { target ->
                            panelEntries[target]?.Content()
                        }
                    }
                }
            }
        }
    }

    companion object {
        private val PANEL_WIDTH = 500.dp
    }
}

@Stable
class PanelSceneStrategy : SceneStrategy<FloconRoute> {

    override fun SceneStrategyScope<FloconRoute>.calculateScene(
        entries: List<NavEntry<FloconRoute>>
    ): Scene<FloconRoute>? {
        val lastEntry = entries.lastOrNull() ?: return null
        val properties = lastEntry.metadata[PanelKey] ?: return null

        return PanelScene(
            key = Unit,
            allEntries = entries,
            properties = properties,
            onBack = onBack
        )
    }

    companion object {

        fun MetadataScope.panel(
            closable: Boolean = true,
            onPinHandler: @Composable (() -> OnPin)? = null
        ) {
            put(
                PanelKey,
                PaneProperties(
                    closable = closable,
                    onPinHandler = onPinHandler
                )
            )
        }
    }
}

data object PanelKey : NavMetadataKey<PaneProperties>

/**
 * The pin state of the groups of panels, see [PanelRoute.pinGroup]. Provided by the app.
 */
interface PanelPinRegistry {

    fun onPinFor(group: String): OnPin?
}

interface OnPin {

    val isPinned: StateFlow<Boolean>

    fun onPin(pinned: Boolean)
}

data class PaneProperties internal constructor(
    val closable: Boolean = false,
    val onPinHandler: @Composable (() -> OnPin)? = null
)
