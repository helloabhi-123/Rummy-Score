package com.rummyscore.app.online

internal fun groupValidationLabel(cards:List<String>,kind:GroupKind,wildRank:Int):String {
    if(kind!=GroupKind.INCOMPLETE)return kind.label
    val natural=cards.map {it.split(':')}.filter {it[2].toInt()!=0 && it[2].toInt()!=wildRank}
    if(cards.size<3 || natural.size<2)return "Invalid group"
    if(natural.map {it[2]}.distinct().size==1)return "Invalid set"
    if(natural.map {it[1]}.distinct().size==1)return "Invalid sequence"
    return "Invalid group"
}
