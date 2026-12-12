package com.rummyscore.app.online

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

internal data class ObservedRound(val number:Int,val points:Map<String,Int>,val winner:String?)
internal class ObservedScoreStore(context:Context,identity:String) {
    private val prefs=context.getSharedPreferences("observed_table_scores_v1",Context.MODE_PRIVATE)
    private val key=MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString(""){"%02x".format(it)}
    fun read():List<ObservedRound> = runCatching {
        val a=JSONArray(prefs.getString(key,"[]"))
        List(a.length()) {i->val r=a.getJSONObject(i);val p=r.getJSONObject("points")
            ObservedRound(r.getInt("number"),p.keys().asSequence().associateWith {p.getInt(it)},
                r.optString("winner").takeIf {it.isNotEmpty()})}.sortedBy {it.number}
    }.getOrDefault(emptyList())
    fun record(room:OnlineRoom):List<ObservedRound> {
        if(room.phase!="finished")return read()
        val round=ObservedRound(room.handNumber,room.players.filter {it.penalty!=null}.associate {it.id to it.penalty!!},room.game?.winnerId)
        val all=(read().filter {it.number!=round.number}+round).sortedBy {it.number}
        val a=JSONArray();all.forEach {r->a.put(JSONObject().put("number",r.number).put("winner",r.winner)
            .put("points",JSONObject(r.points)))}
        check(prefs.edit().putString(key,a.toString()).commit()) {"Cannot save observed score history"}
        return all
    }
}

@Composable internal fun rememberObservedRounds(state:OnlineState,practice:Boolean):Pair<List<ObservedRound>,String?> {
    val room=state.room!!;val context=LocalContext.current
    val store=remember(state.server,room.code,room.selfId){ObservedScoreStore(context,"${state.server}/${room.code}/${room.selfId}")}
    var rounds by remember(store){mutableStateOf(store.read())}
    var error by remember(store){mutableStateOf<String?>(null)}
    LaunchedEffect(room.phase,room.handNumber,room.players) {
        if(room.phase=="finished")try {
            rounds=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){store.record(room)}
        } catch(e:Exception){error=e.message}
    }
    return rounds to error
}

@Composable internal fun LiveScoreSheet(room:OnlineRoom,rounds:List<ObservedRound>,practice:Boolean,error:String?,close:()->Unit) {
    val totals=room.players.associate {p->p.id to if(room.classic)room.totals[p.id] else if(rounds.isNotEmpty() && rounds.all {p.id in it.points})rounds.sumOf {it.points.getValue(p.id)} else null}
    val sorted=room.players.sortedWith(compareBy<OnlineSeat>{if(room.classic)-(totals[it.id]?:0) else totals[it.id]?:Int.MAX_VALUE}.thenBy {it.name})
    AlertDialog(onDismissRequest=close,containerColor=TableColors.Navy,title={Text("Live score table",color=TableColors.Gold)},
        text={Column(Modifier.heightIn(max=350.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(room.classic)"Classic Rummy · higher total won leads" else if(practice)"Current practice hand · lowest penalty is better" else "Official completed rounds observed on this device",color=TableColors.Muted)
            Text("Hand ${room.handNumber} · ${if(room.phase=="finished")"Completed" else "In progress"}",color=TableColors.White)
            error?.let {Text(it,color=TableColors.Invalid)}
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row {Text("Player",Modifier.width(130.dp),color=TableColors.Gold)
                        rounds.forEach {Text("R${it.number}",Modifier.width(48.dp),color=TableColors.Gold)}
                        listOf("Current","Previous","Total","Rank").forEach {Text(it,Modifier.width(60.dp),color=TableColors.Gold)}}
                    sorted.forEachIndexed {index,p->
                        val winner=room.phase=="finished" && room.game?.winnerId==p.id
                        val total=totals[p.id]
                        val rank=total?.let {1+totals.values.filterNotNull().count {other->if(room.classic)other>it else other<it}}
                        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(vertical=6.dp)) {
                            Row(Modifier.width(130.dp),verticalAlignment=Alignment.CenterVertically) {
                                PlayerPicture(p.name,p.avatar,Modifier.size(24.dp))
                                Text(p.name,Modifier.padding(start=4.dp).weight(1f),color=if(winner)TableColors.BrightGold else TableColors.White,
                                    maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=if(winner)FontWeight.Bold else FontWeight.Normal)
                            }
                            rounds.forEach {Text(it.points[p.id]?.toString()?:"—",Modifier.width(48.dp),color=TableColors.White)}
                            val previous=rounds.lastOrNull {it.number<room.handNumber}?.points?.get(p.id)
                            listOf(p.penalty?.toString()?:"—",previous?.toString()?:"—",total?.toString()?:"—",rank?.toString()?:"—")
                                .forEach {Text(it,Modifier.width(60.dp),color=if(winner)TableColors.BrightGold else TableColors.White)}
                        }
                    }
                }
            }
            room.players.forEach {p->Text("${p.name}: ${if(room.phase=="finished" && room.game?.winnerId==p.id)"Round winner" else if(p.dropped)"Dropped" else "${p.cardCount} cards"}",
                color=TableColors.Muted,fontSize=11.sp)}
            if(!practice)Text("Totals include only the rounds this device received. A round winner is determined by a valid declaration; cumulative totals do not end a Points match.",color=TableColors.Muted,fontSize=11.sp)
        }},confirmButton={TextButton(close){Text("Back to table",color=TableColors.Gold)}})
}
