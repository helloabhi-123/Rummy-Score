package com.rummyscore.app.online

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** Attach before the card's visual translation so pointer coordinates stay fixed. */
@Composable
internal fun Modifier.trackCardDrag(
    enabled: Boolean,
    onOffset: (Offset?) -> Unit,
    onRelease: (touch: Offset, movement: Offset) -> Unit,
): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val update by rememberUpdatedState(onOffset)
    val release by rememberUpdatedState(onRelease)
    return onGloballyPositioned { coordinates = it }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        var anchor: Offset? = null
        var movement = Offset.Zero
        var touch: Offset? = null
        fun reset() {
            update(null)
            anchor = null
            touch = null
            movement = Offset.Zero
        }
        try {
            detectDragGestures(
                onDragCancel = ::reset,
                onDragEnd = {
                    val drop = touch
                    if (drop != null) release(drop, movement)
                    reset()
                },
                onDrag = { change, overSlop ->
                    change.consume()
                    val start = anchor ?: (change.position - overSlop).also { anchor = it }
                    movement = change.position - start
                    touch = coordinates?.takeIf { it.isAttached }?.localToRoot(change.position)
                    update(movement)
                },
            )
        } finally {
            reset()
        }
    }
}
