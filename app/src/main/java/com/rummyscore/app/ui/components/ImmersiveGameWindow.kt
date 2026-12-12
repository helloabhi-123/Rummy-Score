package com.rummyscore.app.ui.components

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

@Composable internal fun ImmersiveGameWindow(active: Boolean) {
    val view=LocalView.current
    DisposableEffect(view,active) {
        val activity=view.context as? Activity
        if(!active || activity==null) {
            onDispose { }
        } else {
            val controller=WindowCompat.getInsetsController(activity.window,view)
            val insets=ViewCompat.getRootWindowInsets(view)
            val statusVisible=insets?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: true
            val navigationVisible=insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) ?: true
            val previousBehavior=controller.systemBarsBehavior
            controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.systemBarsBehavior=previousBehavior
                if(statusVisible)controller.show(WindowInsetsCompat.Type.statusBars())
                if(navigationVisible)controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}
