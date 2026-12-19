package dev.sisyphus.navify

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal const val HOLD_SEEK_STEP_MS = 2_000L
private const val HOLD_SEEK_INTERVAL_MS = 200L

/** A tap skips tracks; a long press seeks repeatedly and must never also issue a skip. */
@Composable
internal fun HoldSeekButton(icon: ImageVector, description: String, onClick: () -> Unit,
    onHold: (() -> Unit)?, holdLabel: String, enabled: Boolean = true, iconSize: Dp = 30.dp) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val active = enabled && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val seek by rememberUpdatedState(onHold)
    var holding by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { holding = false }
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            if (it is PressInteraction.Release || it is PressInteraction.Cancel) holding = false
        }
    }
    LaunchedEffect(pressed, holding, active, lifecycle) {
        if (!pressed || !active) holding = false
        else if (holding) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive && pressed && holding) {
                delay(HOLD_SEEK_INTERVAL_MS)
                if (pressed && holding) seek?.invoke()
            }
        }
    }
    Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(
        enabled = active, role = Role.Button, interactionSource = interactions, indication = ripple(),
        onClick = onClick,
        onLongClickLabel = holdLabel,
        onLongClick = if (onHold == null) null else ({ holding = true; seek?.invoke() }),
    ), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(iconSize), tint = Color.White)
    }
}

/** Saturating arithmetic keeps holds within this audio, including an unknown-duration stream. */
internal fun seekPosition(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
    val end = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
    val position = positionMs.coerceIn(0, end)
    return if (deltaMs >= 0) position + minOf(deltaMs, end - position)
    else position - minOf(position, if (deltaMs == Long.MIN_VALUE) Long.MAX_VALUE else -deltaMs)
}
