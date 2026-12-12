package com.rummyscore.app.online

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rummyscore.app.R
import kotlinx.coroutines.delay

internal object TableColors {
    val Navy=Color(0xFF10172F);val Panel=Color(0xF017243C);val Gold=Color(0xFFD4AF37)
    val BrightGold=Color(0xFFFFD54F);val White=Color(0xFFFFFEFA);val Muted=Color(0xFFB8C9DA)
    val Felt=Color(0xFF0799B5);val Valid=Color(0xFF20D66B);val Invalid=Color(0xFFE53935)
}

@Composable internal fun PremiumRoom(modifier:Modifier=Modifier) {
    Image(painterResource(R.drawable.premium_room),null,modifier,contentScale=ContentScale.Crop)
}

@Composable internal fun PremiumFelt(modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val radius=CornerRadius(size.height*.43f)
        drawRoundRect(Color(0x65000000),topLeft=Offset(0f,9.dp.toPx()),cornerRadius=radius)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF505361),Color(0xFF10121B),Color(0xFF353B49))),cornerRadius=radius)
        drawRoundRect(TableColors.Gold,topLeft=Offset(5.dp.toPx(),5.dp.toPx()),
            size=Size(size.width-10.dp.toPx(),size.height-10.dp.toPx()),cornerRadius=radius,style=Stroke(2.dp.toPx()))
        val inset=13.dp.toPx();val inner=Size(size.width-2*inset,size.height-2*inset)
        drawRoundRect(Brush.radialGradient(listOf(Color(0xFF18B9CF),TableColors.Felt,Color(0xFF056477)),
            center=Offset(size.width*.52f,size.height*.40f),radius=size.width*.55f),
            topLeft=Offset(inset,inset),size=inner,cornerRadius=CornerRadius(inner.height*.43f))
        // Deterministic fine felt fibres; no animated noise or bitmap stretching.
        for(i in 1..85) {
            val x=inset+inner.width*i/86f
            val edge=kotlin.math.abs(i/86f-.5f)*2
            val margin=inner.height*.16f*edge*edge
            drawLine(Color.White.copy(alpha=.018f),Offset(x,inset+margin),Offset(x,size.height-inset-margin),.5f)
        }
        drawRoundRect(Color(0xAA002C40),topLeft=Offset(inset,inset),size=inner,
            cornerRadius=CornerRadius(inner.height*.43f),style=Stroke(3.dp.toPx()))
        drawRoundRect(Color(0x7783D8E3),topLeft=Offset(inset+2,inset+2),size=Size(inner.width-4,inner.height-4),
            cornerRadius=CornerRadius(inner.height*.43f),style=Stroke(1.dp.toPx()))
    }
}

internal data class TableClock(val remaining:Long?,val progress:Float) {
    val color get()=when {remaining==null || remaining>15000->TableColors.BrightGold
        remaining>5000->Color(0xFFFFAA39);else->TableColors.Invalid}
}
@Composable internal fun rememberTableClock(room:OnlineRoom):TableClock {
    val received=remember(room.serverNow){SystemClock.elapsedRealtime()}
    var remaining by remember(room.deadlineAt,room.serverNow){mutableStateOf<Long?>(null)}
    LaunchedEffect(room.deadlineAt,room.serverNow,room.phase) {
        if(room.deadlineAt==null || room.phase!="playing") {remaining=null;return@LaunchedEffect}
        do {
            remaining=RecoveryRules.remainingMillis(room.deadlineAt,room.serverNow,SystemClock.elapsedRealtime()-received)
            if(remaining==0L)break
            delay(200)
        } while(true)
    }
    return TableClock(remaining,((remaining?:room.turnMs).toFloat()/room.turnMs).coerceIn(0f,1f))
}

@Composable internal fun PremiumPlayerSeat(player:OnlineSeat,active:Boolean,clock:TableClock,
    motion:Boolean,modifier:Modifier=Modifier,offline:Boolean=false) {
    val emphasis by animateFloatAsState(if(active)1f else .15f,tween(if(motion)240 else 0),label="Active player")
    val progress by animateFloatAsState(if(active)clock.progress else 1f,tween(if(motion)200 else 0),label="Server turn progress")
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(42.dp),contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                if(active) drawCircle(clock.color.copy(alpha=.18f*emphasis),radius=size.minDimension/2)
                drawCircle(if(active)clock.color else TableColors.Gold.copy(alpha=.5f),style=Stroke(2.dp.toPx()))
                if(active && clock.remaining!=null)drawArc(clock.color,-90f,360f*progress,false,
                    topLeft=Offset(1.dp.toPx(),1.dp.toPx()),size=Size(size.width-2.dp.toPx(),size.height-2.dp.toPx()),
                    style=Stroke(3.dp.toPx(),cap=StrokeCap.Round))
            }
            PlayerPicture(player.name,player.avatar,Modifier.size(34.dp))
            if(player.cardCount>0)CardBack(Modifier.align(Alignment.BottomEnd).offset(x=9.dp).size(12.dp,17.dp))
        }
        Column(Modifier.background(TableColors.Panel,RoundedCornerShape(9.dp)).padding(horizontal=5.dp,vertical=2.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Text(player.name,color=TableColors.White,fontSize=10.sp,lineHeight=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(player.penalty?.let{"$it points"}?:if(player.dropped)"Dropped" else "${player.cardCount} cards · ${if(offline)"Practice" else if(player.online)"Online" else "Rejoining"}",
                color=TableColors.Muted,fontSize=8.sp,lineHeight=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable internal fun GameAction(label:String,enabled:Boolean=true,primary:Boolean=false,click:()->Unit) {
    val view=LocalView.current;val context=LocalContext.current
    val colors=ButtonDefaults.buttonColors(containerColor=if(primary)TableColors.Gold else TableColors.Panel,
        contentColor=if(primary)TableColors.Navy else TableColors.White,
        disabledContainerColor=TableColors.Panel.copy(alpha=.65f),disabledContentColor=TableColors.Muted.copy(alpha=.45f))
    Button({
        if(context.getSharedPreferences("gameplay_experience_v1",0).getBoolean("sound",false))
            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
        click()
    },enabled=enabled,colors=colors,shape=RoundedCornerShape(12.dp),
        border=androidx.compose.foundation.BorderStroke(1.dp,TableColors.Gold.copy(alpha=if(enabled).7f else .2f)),
        contentPadding=PaddingValues(horizontal=9.dp,vertical=0.dp),modifier=Modifier.heightIn(min=36.dp).defaultMinSize(minWidth=36.dp)) {
        Text(label,fontSize=10.sp,maxLines=1,fontWeight=if(primary)FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable internal fun PublishedCard(id:String,modifier:Modifier,motion:Boolean) {
    val reveal=remember(id){Animatable(if(motion)0f else 1f)}
    LaunchedEffect(id,motion){if(motion)reveal.animateTo(1f,tween(180)) else reveal.snapTo(1f)}
    TableCardFace(id,modifier.graphicsLayer {alpha=reveal.value;translationY=-(1f-reveal.value)*12.dp.toPx()})
}
