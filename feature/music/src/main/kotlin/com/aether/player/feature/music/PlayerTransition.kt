package com.aether.player.feature.music

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

internal enum class PlayerElement { Cover, Previous, PlayPause, Next }

@OptIn(ExperimentalSharedTransitionApi::class)
internal class PlayerTransition(
    val shared: SharedTransitionScope,
    val page: AnimatedVisibilityScope,
)

internal val LocalPlayerTransition = staticCompositionLocalOf<PlayerTransition?> { null }

// Match the controls as well as the artwork. The two layouts measure their
// own destinations, including after rotation, without hard-coded trajectories.
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.playerElement(element: PlayerElement): Modifier {
    val motion = LocalPlayerTransition.current ?: return this
    return with(motion.shared) {
        this@playerElement.sharedElement(
            sharedContentState = rememberSharedContentState(element),
            animatedVisibilityScope = motion.page,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.94f, stiffness = 380f) },
        )
    }
}
