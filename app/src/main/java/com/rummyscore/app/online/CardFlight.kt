package com.rummyscore.app.online

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

internal data class DiscardFlight(val id:String,val from:Rect,val to:Rect)
@Composable internal fun CardFlight(flight:DiscardFlight?,origin:Rect?,finished:()->Unit) {
    if(flight==null || origin==null)return
    val progress=remember(flight){Animatable(0f)}
    LaunchedEffect(flight){progress.animateTo(1f,tween(250));finished()}
    val density=LocalDensity.current
    val t=progress.value
    val x=flight.from.left+(flight.to.left-flight.from.left)*t-origin.left
    val y=flight.from.top+(flight.to.top-flight.from.top)*t-origin.top
    with(density) {
        RealPlayingCard(flight.id,Modifier.offset {IntOffset(x.toInt(),y.toInt())}
            .size((flight.from.width+(flight.to.width-flight.from.width)*t).toDp(),
                (flight.from.height+(flight.to.height-flight.from.height)*t).toDp())
            .graphicsLayer {rotationZ=8f*kotlin.math.sin(t*Math.PI).toFloat();alpha=1f-t*.25f})
    }
}
