package com.rummyscore.app.online
internal data class HandGeometry(val cardWidth:Float,val stride:Float,val gap:Float,val groupWidths:List<Float>)
internal fun fitHand(sizes:List<Int>,width:Float,desiredCardWidth:Float):HandGeometry {
    require(sizes.isNotEmpty() && sizes.all {it>0} && width>0 && desiredCardWidth>0)
    val count=sizes.sum();val groups=sizes.size;val gap=minOf(7f,width*.012f)
    val available=(width-gap*(groups-1)).coerceAtLeast(1f)
    val card=minOf(desiredCardWidth,available/(groups+(count-groups)*.38f))
    val stride=if(count==groups)0f else ((available-groups*card)/(count-groups)).coerceIn(card*.38f,card*.78f)
    return HandGeometry(card,stride,gap,sizes.map {card+(it-1)*stride})
}
