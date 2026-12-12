package com.rummyscore.app

import android.app.Application
import androidx.lifecycle.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.app.practice.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticePersistenceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as Application
    private fun main(action:()->Unit)=instrumentation.runOnMainSync(action)
    private fun waitFor(condition:()->Boolean) {
        val end=System.currentTimeMillis()+30000
        while(!condition()) { check(System.currentTimeMillis()<end){"Practice did not finish saving or thinking"};Thread.sleep(20) }
    }
    private fun create(store:ViewModelStore):PracticeModel {
        var model:PracticeModel?=null
        main { model=ViewModelProvider(object:ViewModelStoreOwner { override val viewModelStore=store },
            ViewModelProvider.AndroidViewModelFactory.getInstance(app))[PracticeModel::class.java] }
        return model!!
    }
    @Test fun coinSettlementResumeAndFreeRefillSurviveRecreation() {
        check(app.packageName.endsWith(".benchmark"))
        val prefs=app.getSharedPreferences("computer_practice_v1",0)
        prefs.edit().clear().commit()
        val first=ViewModelStore();val second=ViewModelStore();val third=ViewModelStore()
        try {
            val model=create(first);waitFor{!model.state.value.busy}
            assertEquals(1000,model.state.value.balance)
            main{model.start()};waitFor{!model.state.value.busy}
            val original=model.state.value.game!!
            main{model.action(JSONObject().put("type","draw").put("source","closed"))};waitFor{!model.state.value.busy}
            val drawn=model.state.value.game!!
            assertEquals(14,drawn.human.size)
            main{first.clear()}
            val restored=create(second);waitFor{!restored.state.value.busy}
            assertEquals(original.id,restored.state.value.game!!.id)
            assertEquals(drawn,restored.state.value.game)
            main{restored.action(JSONObject().put("type","discard").put("cardId",drawn.human.last()))}
            waitFor{!restored.state.value.busy}
            assertEquals("you",restored.state.value.game!!.turn)
            assertEquals(13,restored.state.value.game!!.human.size)
            main{restored.action(JSONObject().put("type","drop"))};waitFor{!restored.state.value.busy}
            assertEquals(960,restored.state.value.balance)
            main{restored.action(JSONObject().put("type","drop"))};waitFor{!restored.state.value.busy}
            assertEquals(960,restored.state.value.balance)
            main{second.clear()}
            val snapshot=JSONObject(prefs.getString("snapshot",null)!!).put("balance",0)
            prefs.edit().putString("snapshot",snapshot.toString()).commit()
            val empty=create(third);waitFor{!empty.state.value.busy}
            main{empty.refill()};waitFor{!empty.state.value.busy}
            assertEquals(1000,empty.state.value.balance);assertNull(empty.state.value.game)
            assertEquals(1000,JSONObject(prefs.getString("snapshot",null)!!).getInt("balance"))
        } finally {
            main{first.clear();second.clear();third.clear()}
            prefs.edit().clear().commit()
        }
    }

    @Test fun aSavedComputerTurnCompletesAfterRestart() {
        check(app.packageName.endsWith(".benchmark"))
        val prefs=app.getSharedPreferences("computer_practice_v1",0)
        prefs.edit().clear().commit()
        val first=ViewModelStore();val second=ViewModelStore()
        try {
            val model=create(first);waitFor{!model.state.value.busy}
            main{model.start()};waitFor{!model.state.value.busy}
            val pending = model.state.value.game!!.copy(turn = "computer")
            // A random practice deal can let the computer legally win on this turn.
            val expected = PracticeRules.computerTurn(pending)
            val expectedBalance = if (expected.winner == "computer") 1000 - expected.penalty else 1000
            main{first.clear()}
            val snapshot=JSONObject(prefs.getString("snapshot",null)!!)
            snapshot.getJSONObject("game").put("turn","computer")
            prefs.edit().putString("snapshot",snapshot.toString()).commit()
            val restored = create(second)
            waitFor {
                val state = restored.state.value
                !state.busy && state.game?.turn == expected.turn
            }
            assertEquals(expected, restored.state.value.game)
            assertEquals(expectedBalance, restored.state.value.balance)
            assertEquals(expectedBalance, JSONObject(prefs.getString("snapshot", null)!!).getInt("balance"))
        } finally {
            main{first.clear();second.clear()}
            prefs.edit().clear().commit()
        }
    }
}
