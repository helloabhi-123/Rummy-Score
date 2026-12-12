package com.rummyscore.app.online

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlin.math.abs

@Composable internal fun GroupedHandRow(hand:List<String>,assessments:List<GroupAssessment>,assignments:Map<String,Int>,
    selected:Set<String>,enabled:Boolean,onSelect:(String)->Unit,onMove:(String,String,Boolean)->Unit,
    onRemoveGroup:(Int)->Unit,cardHeight:Dp=90.dp,motion:Boolean=true,onBounds:(String,Rect)->Unit={_,_->},wildRank:Int=0, showGroups:Boolean=true, onTableDrop:(String,Offset)->Unit={_,_->}) {
    val locations=remember {mutableMapOf<String,LayoutCoordinates>()}
    val entered=remember {mutableSetOf<String>()}
    var dragging by remember {mutableStateOf<String?>(null)}
    val move by rememberUpdatedState(onMove);val currentHand by rememberUpdatedState(hand)
    val groups=(0..4).map {n->n to hand.filter {(assignments[it]?:0)==n}}.filter {it.second.isNotEmpty()}
    if(groups.isEmpty())return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val geometry=fitHand(groups.map {it.second.size+if(showGroups && hand.size==13 && it.first==0)1 else 0},maxWidth.value,cardHeight.value*44f/62f)
        val actualHeight=(geometry.cardWidth*62f/44f).dp
        val detailsHeight=with(LocalDensity.current){10.sp.toDp()}
        val starts=geometry.groupWidths.indices.map {i->geometry.groupWidths.take(i).sum()+geometry.gap*i}
        Box(Modifier.fillMaxWidth().height(actualHeight + 8.dp + (if (showGroups) 22.dp + detailsHeight else 0.dp))) {
            // One stable composition key per physical card, across every group.
            hand.forEach {id->key(id) {
                val groupIndex=groups.indexOfFirst {id in it.second}
                val number=groups[groupIndex].first
                val index=groups[groupIndex].second.indexOf(id)
                val target=starts[groupIndex]+geometry.stride*index
                val x by animateDpAsState(target.dp,tween(if(motion)180 else 0),label="Card arrangement")
                val lift by animateDpAsState(if(id in selected)(-5).dp else 0.dp,tween(if(motion)140 else 0),label="Card selection")
                val newCard=remember(id){entered.add(id)}
                val entrance=remember(id){Animatable(if(motion && newCard)0f else 1f)}
                LaunchedEffect(id,motion) {
                    if(motion && newCard)entrance.animateTo(1f,tween(220,delayMillis=if(hand.size==14)0 else index*12)) else entrance.snapTo(1f)
                }
                var drag by remember(id) { mutableStateOf<Offset?>(null) }
                RealPlayingCard(id,Modifier.offset(x=x,y=8.dp+lift).size(geometry.cardWidth.dp,actualHeight)
                    // Keep neighboring card corners reachable even while a card is selected.
                    .zIndex(if (dragging == id) 1f else 0f)
                    .onGloballyPositioned { locations[id] = it; onBounds(id, it.boundsInRoot()) }
                    .trackCardDrag(enabled, onOffset = { offset ->
                        drag = offset
                        if (offset != null) dragging = id else if (dragging == id) dragging = null
                    }, onRelease = { touch, movement ->
                        val source = locations[id]?.takeIf { it.isAttached }?.boundsInRoot()
                        val sourceIndex = currentHand.indexOf(id)
                        if (source != null && sourceIndex >= 0) {
                            if (touch.y in source.top..source.bottom) {
                                val dropCenter = source.center.x + movement.x
                                val targetIndex = currentHand.indices.minByOrNull { index ->
                                    val center = locations[currentHand[index]]?.takeIf { it.isAttached }?.boundsInRoot()?.center?.x
                                    center?.let { abs(it - dropCenter) } ?: Float.POSITIVE_INFINITY
                                }
                                if (targetIndex != null && targetIndex != sourceIndex) {
                                    move(id, currentHand[targetIndex], targetIndex > sourceIndex)
                                }
                            } else {
                                onTableDrop(id, touch)
                            }
                        }
                    })
                    .graphicsLayer {
                        translationX=drag?.x ?: 0f
                        translationY=(drag?.y ?: 0f)-(1f-entrance.value)*72.dp.toPx()
                        alpha=entrance.value;scaleX=.85f+.15f*entrance.value;scaleY=scaleX
                    },
                    selected=id in selected || dragging==id,
                    description="${cardLabel(id)}, ${if(number==0)"Ungrouped" else "Group $number"}, copy ${id.substringBefore(':').toInt()+1}",
                    onClick={if(enabled)onSelect(id)})
            }}
            if (showGroups) groups.forEachIndexed {i,(number,cards)->key(number) {
                val summary=assessments.firstOrNull {it.number==number}
                val kind=summary?.kind?:GroupKind.INCOMPLETE
                val strip=when {number==0->TableColors.Panel;kind==GroupKind.INCOMPLETE->TableColors.Invalid;else->TableColors.Valid.copy(alpha=.92f)}
                val x by animateDpAsState(starts[i].dp,tween(if(motion)180 else 0),label="Group position")
                Column(Modifier.offset(x=x,y=actualHeight+8.dp).width(geometry.groupWidths[i].dp)) {
                    Row(Modifier.fillMaxWidth().height(22.dp).background(strip,RoundedCornerShape(bottomStart=5.dp,bottomEnd=5.dp)),verticalAlignment=Alignment.CenterVertically) {
                        Text(if(number==0)"Ungrouped" else "G$number · ${groupValidationLabel(cards,kind,wildRank)}",
                            color=TableColors.White,fontSize=if(cards.size==1)8.sp else 9.sp,lineHeight=11.sp,
                            maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f).padding(start=3.dp))
                        if(number>0)IconButton({onRemoveGroup(number)},enabled=enabled,modifier=Modifier.size(22.dp)) {
                            Icon(Icons.Outlined.Close,"Ungroup G$number",tint=TableColors.White,modifier=Modifier.size(13.dp))
                        }
                    }
                    val pointsLabel = when {
                        summary == null -> "Selected discard"
                        cards.size == 1 -> "${summary.value} pts"
                        else -> "${summary.value} pts · ${summary.penalty} penalty"
                    }
                    Text(pointsLabel,color=TableColors.Muted,fontSize=8.sp,lineHeight=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }}
        }
    }
}
