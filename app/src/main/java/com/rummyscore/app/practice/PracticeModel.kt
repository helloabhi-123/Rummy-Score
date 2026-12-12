package com.rummyscore.app.practice

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rummyscore.app.online.strings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

internal data class PracticeState(val balance: Int=1000, val game: PracticeGame?=null, val busy: Boolean=false, val error: String?=null, val change: Int=0)

internal class PracticeModel(application: Application): AndroidViewModel(application) {
    private val prefs=application.getSharedPreferences("computer_practice_v1",0)
    private val mutable=MutableStateFlow(PracticeState(busy=true))
    val state=mutable.asStateFlow()
    init {
        viewModelScope.launch {
            try {
                val saved=withContext(Dispatchers.IO){prefs.getString("snapshot",null)}
                if(saved!=null) {
                    val json=JSONObject(saved)
                    mutable.value=PracticeState(json.getInt("balance"),json.optJSONObject("game")?.let(::readGame),change=json.optInt("change"))
                }
                mutable.value=mutable.value.copy(busy=false)
                runComputer()
            } catch(error:Exception) { mutable.value=mutable.value.copy(busy=false,error="Could not restore practice: ${error.message}") }
        }
    }
    private fun readGame(j: JSONObject)=PracticeGame(j.getString("id"),j.getJSONArray("human").strings(),
        j.getJSONArray("computer").strings(),j.getJSONArray("stock").strings(),j.getJSONArray("discard").strings(),
        j.getString("indicator"),j.getString("turn"),j.getString("stage"),j.optString("picked").takeUnless { it=="null" || it.isEmpty() },
        j.optString("winner").takeUnless { it=="null" || it.isEmpty() },j.getInt("penalty"),j.getString("reason"))
    private fun encode(state:PracticeState):String {
        val game=state.game?.let { g -> JSONObject().put("id",g.id).put("human",JSONArray(g.human)).put("computer",JSONArray(g.computer))
            .put("stock",JSONArray(g.stock)).put("discard",JSONArray(g.discard)).put("indicator",g.indicator)
            .put("turn",g.turn).put("stage",g.stage).put("picked",g.picked).put("winner",g.winner)
            .put("penalty",g.penalty).put("reason",g.reason) }
        return JSONObject().put("balance",state.balance).put("game",game?:JSONObject.NULL).put("change",state.change).toString()
    }
    private suspend fun save(next:PracticeState) {
        val text=encode(next)
        withContext(Dispatchers.IO){check(prefs.edit().putString("snapshot",text).commit()){"Could not save practice progress"}}
        mutable.value=next.copy(busy=true)
    }
    private fun task(block:suspend ()->Unit) {
        if(mutable.value.busy)return
        mutable.value=mutable.value.copy(busy=true,error=null)
        viewModelScope.launch {
            try {block();runComputer()}
            catch(error:Exception){mutable.value=mutable.value.copy(error=error.message?:"Practice action failed")}
            finally {mutable.value=mutable.value.copy(busy=false)}
        }
    }
    private suspend fun deal(refillIfEmpty: Boolean) {
        check(mutable.value.game?.winner!=null || mutable.value.game==null){"Resume your saved hand"}
        val balance=if(refillIfEmpty && mutable.value.balance==0)1000 else mutable.value.balance
        check(balance>0){"Use the free refill first"}
        save(mutable.value.copy(game=PracticeRules.newGame(),balance=balance,change=0))
    }
    fun start()=task { deal(false) }
    fun playAgain()=task { deal(true) }
    fun refill()=task {
        check(mutable.value.balance==0 && mutable.value.game?.winner!=null){"Refill is available after an empty balance"}
        save(mutable.value.copy(balance=1000,game=null,change=0))
    }
    private suspend fun applyGame(game:PracticeGame) {
        val previous=mutable.value
        val balance=if(game.winner!=null && previous.game?.winner==null)PracticeRules.settle(previous.balance,game) else previous.balance
        save(previous.copy(game=game,balance=balance,change=if(game.winner!=null)balance-previous.balance else 0))
    }
    private suspend fun runComputer() {
        val game=mutable.value.game ?: return
        if(game.turn!="computer" || game.winner!=null)return
        mutable.value=mutable.value.copy(busy=true)
        try {
            delay(600)
            val next=withContext(Dispatchers.Default){PracticeRules.computerTurn(game)}
            applyGame(next)
        } finally {mutable.value=mutable.value.copy(busy=false)}
    }
    fun action(move:JSONObject)=task {
        val game=checkNotNull(mutable.value.game)
        check(game.winner==null){"This hand is finished"}
        val next=withContext(Dispatchers.Default) {
            when(move.getString("type")) {
                "draw" -> PracticeRules.draw(game,"you",move.getString("source")=="open")
                "discard" -> PracticeRules.discard(game,"you",move.getString("cardId"))
                "declare" -> {
                    val groups=move.getJSONArray("groups")
                    PracticeRules.discard(game,"you",move.getString("cardId"),List(groups.length()){groups.getJSONArray(it).strings()})
                }
                "drop" -> PracticeRules.drop(game)
                else -> error("Unsupported practice action")
            }
        }
        applyGame(next)
    }
    fun retry()=task {}
    fun dismiss(){mutable.value=mutable.value.copy(error=null)}
}
