package com.rummyscore.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.app.online.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OnlineRecoveryTest {
    @Test fun pendingRequestSurvivesVaultRecreationWithoutPlaintextCredentials() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".benchmark")) { "Use the isolated test package" }
        val vault = OnlineSessionVault(context)
        vault.clear()
        try {
            val id = UUID.randomUUID().toString()
            val body = JSONObject().put("requestId", id).put("version", 8).put("action", JSONObject().put("type", "draw").put("source", "closed")).toString()
            val pending = JSONObject().put("kind", CommandKind.ACTION.name).put("roomCode", "ABC234").put("playerId", "sample")
                .put("requestId", id).put("body", body).put("label", "draw")
            vault.write(JSONObject().put("token", "private-sample-token").put("pending", pending).put("room", "ABC234"))
            val raw = context.getSharedPreferences("online_session_v1", 0).getString("sealed", "")!!
            assertFalse(raw.contains("private-sample-token")); assertFalse(raw.contains(id)); assertFalse(raw.contains(body))
            val restored = OnlineSessionVault(context).read()!!
            assertEquals("private-sample-token", restored.getString("token"))
            val p = restored.getJSONObject("pending")
            val command = PendingCommand(CommandKind.valueOf(p.getString("kind")), p.getString("roomCode"), p.getString("playerId"),
                p.getString("requestId"), p.getString("body"), p.getString("label"))
            assertEquals(id, command.requestId); assertEquals(body, command.body)
        } finally { vault.clear() }
    }
    @Test fun modifiedEncryptedQueueIsRejected() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".benchmark"))
        val vault = OnlineSessionVault(context); vault.clear()
        try {
            vault.write(JSONObject().put("token", "sample").put("pending", "sample-command"))
            val prefs = context.getSharedPreferences("online_session_v1", 0)
            val raw = prefs.getString("sealed", null)!!; val parts = raw.split('.')
            val bytes = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)
            bytes[0] = (bytes[0].toInt() xor 1).toByte()
            check(prefs.edit().putString("sealed", parts[0] + "." + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)).commit())
            assertNull(OnlineSessionVault(context).read())
        } finally { vault.clear() }
    }
    private fun snapshot(): JSONObject {
        val player = JSONObject().put("id", "me").put("name", "Sample").put("approved", true).put("ready", true)
            .put("online", true).put("cardCount", 13).put("dropped", false).put("penalty", JSONObject.NULL)
        val hand = JSONArray((1..13).map { "0:S:$it" })
        val game = JSONObject().put("hand", hand).put("indicator", "1:H:5").put("wildRank", 5).put("discardTop", "1:C:7")
            .put("closedCount", 77).put("turnId", "me").put("stage", "draw").put("winnerId", JSONObject.NULL)
        return JSONObject().put("protocol", 2).put("code", "ABC234").put("version", 8).put("phase", "playing")
            .put("hostId", "me").put("selfId", "me").put("players", JSONArray().put(player)).put("game", game)
            .put("serverNow", 1700000000000).put("deadlineAt", 1700000060000)
            .put("policy", JSONObject().put("turnMs", 60000).put("restartGraceMs", 90000))
            .put("lastEvent", JSONObject().put("kind", "server_resumed").put("playerId", JSONObject.NULL))
    }
    @Test fun recoverySnapshotKeepsTimingAndRejectsMalformedCards() {
        val json = snapshot(); val room = parseRoom(json)
        assertEquals(60000L, room.turnMs); assertEquals(90000L, room.restartGraceMs)
        assertEquals(1700000060000L, room.deadlineAt); assertEquals("server_resumed", room.eventKind)
        assertEquals(13, room.game!!.hand.size)
        json.getJSONObject("game").getJSONArray("hand").put(0, "bad-card")
        assertThrows(IllegalArgumentException::class.java) { parseRoom(json) }
        assertThrows(IllegalArgumentException::class.java) { parseRoom(snapshot().put("protocol", 1)) }
    }
}
