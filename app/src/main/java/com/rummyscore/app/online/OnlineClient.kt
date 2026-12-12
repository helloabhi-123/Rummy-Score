package com.rummyscore.app.online

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.rummyscore.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class OnlineSeat(val id: String, val name: String, val approved: Boolean, val ready: Boolean,
    val online: Boolean, val cardCount: Int, val dropped: Boolean, val penalty: Int?, val avatar: String = "logo")
data class OnlineGame(val hand: List<String>, val indicator: String, val wildRank: Int,
    val discardTop: String?, val closedCount: Int, val turnId: String, val stage: String, val winnerId: String?)
data class OnlineRoom(val code: String, val version: Int, val phase: String, val hostId: String,
    val selfId: String, val players: List<OnlineSeat>, val game: OnlineGame?, val serverNow: Long = 0,
    val deadlineAt: Long? = null, val turnMs: Long = 60000, val restartGraceMs: Long = 90000,
    val eventKind: String? = null, val eventPlayerId: String? = null, val classic: Boolean = false, val melds: List<List<String>> = emptyList(), val totals: Map<String,Int> = emptyMap(), val picked: String? = null, val doubleScore: Boolean = false,
    val handNumber: Int = 1, val finalHands: Map<String,List<String>> = emptyMap(),
    val playerLimit: Int = 6)
fun JSONArray.strings(): List<String> = List(length()) { getString(it) }
fun parseRoom(json: JSONObject): OnlineRoom {
    require(json.optInt("protocol") == 2) { "Update the game service and app to the same protocol version" }
    val classic = json.optString("rules") == "classic-rum-v1"
    val details = json.optJSONObject("game")
    val seats = json.getJSONArray("players")
    val game = json.optJSONObject("game")?.let { g -> OnlineGame(g.getJSONArray("hand").strings(),
        g.optString("indicator"), g.optInt("wildRank"), g.optString("discardTop").takeUnless { it == "null" || it.isEmpty() },
        g.getInt("closedCount"), g.getString("turnId"), g.getString("stage"),
        g.optString("winnerId").takeUnless { it == "null" || it.isEmpty() }) }
    val room = OnlineRoom(json.getString("code"), json.getInt("version"), json.getString("phase"),
        json.getString("hostId"), json.getString("selfId"), List(seats.length()) { index ->
            val p = seats.getJSONObject(index)
            OnlineSeat(p.getString("id"), p.getString("name"), p.getBoolean("approved"), p.getBoolean("ready"),
                p.getBoolean("online"), p.getInt("cardCount"), p.getBoolean("dropped"),
                if (p.isNull("penalty")) null else p.getInt("penalty"), p.optString("avatar", "logo"))
        }, game, json.getLong("serverNow"), if (json.isNull("deadlineAt")) null else json.getLong("deadlineAt"),
        json.getJSONObject("policy").getLong("turnMs"), json.getJSONObject("policy").getLong("restartGraceMs"),
        json.optJSONObject("lastEvent")?.optString("kind"), json.optJSONObject("lastEvent")?.optString("playerId")?.takeUnless { it == "null" }, classic,
        details?.optJSONArray("melds")?.let { a -> List(a.length()) { a.getJSONArray(it).strings() } }.orEmpty(),
        details?.optJSONObject("totals")?.let { t -> t.keys().asSequence().associateWith { t.getInt(it) } }.orEmpty(),
        details?.optString("picked")?.takeUnless { it == "null" }, details?.optBoolean("double") == true,
        json.optInt("handNumber",1),json.optJSONObject("finalHands")?.let { h ->
            require(json.getString("phase")=="finished" || h.length()==0) { "Hands cannot be revealed during play" }
            h.keys().asSequence().associateWith { h.getJSONArray(it).strings() }
        }.orEmpty(),json.optInt("playerLimit",6))
    require(room.playerLimit in 2..6 && room.players.size<=room.playerLimit) { "Invalid player limit" }
    require(room.handNumber>0 && room.finalHands.all { (id,cards) ->
        room.players.any { it.id==id } && cards.size<=14 && cards.distinct().size==cards.size &&
            cards.all { it.matches(Regex("[01]:(?:[SHCD]:(?:[1-9]|1[0-3])|J:0)")) }
    }) { "Invalid final hands" }
    require(room.code.matches(Regex("[A-Z2-9]{6}")) && room.version > 0 && room.serverNow > 0 &&
        room.phase in listOf("lobby", "playing", "finished") && room.players.size in 1..6 &&
        room.players.map { it.id }.distinct().size == room.players.size && room.players.any { it.id == room.selfId } &&
        room.turnMs in 1000L..86400000L && room.restartGraceMs in 1000L..86400000L) { "Invalid room snapshot" }
    game?.let { g ->
        val physicalCard = Regex("[01]:(?:[SHCD]:(?:[1-9]|1[0-3])|J:0)")
        require((if (classic) g.hand.size in 0..11 else g.hand.size in 13..14) && g.hand.distinct().size == g.hand.size &&
            (g.hand + listOfNotNull(g.indicator.takeUnless { classic }, g.discardTop)).all { it.matches(physicalCard) } &&
            g.stage in listOf("draw", "discard") && (classic || g.wildRank in 1..13) &&
            room.players.any { it.id == g.turnId }) { "Invalid private hand snapshot" }
    }
    require(room.phase == "lobby" || game != null) { "Missing game snapshot" }
    return room
}

class OnlineApiException(val status: Int, message: String, val code: String? = null) : Exception(message)
class OnlineClient(val baseUrl: String) {
    init {
        val uri = URI(baseUrl)
        val development = BuildConfig.DEBUG && uri.scheme == "http" && uri.host in listOf("10.0.2.2", "127.0.0.1", "localhost")
        require((uri.scheme == "https" || development) && uri.host != null && uri.userInfo == null &&
            uri.query == null && uri.fragment == null && uri.path in listOf("", "/")) { "Use the trusted HTTPS game-server address. Debug builds also allow the local emulator server." }
    }
    suspend fun request(path: String, token: String? = null, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000; connection.readTimeout = 27_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.requestMethod = "POST"; connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) { val count = input.read(buffer); if (count < 0) break
                    require(output.size() + count <= 262144) { "Game-server response was too large" }; output.write(buffer, 0, count) }
                output.toByteArray()
            } ?: byteArrayOf()
            val json = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)) }.getOrNull()
            if (status !in 200..299) throw OnlineApiException(status, json?.optString("error")?.take(180) ?: "Game server returned $status", json?.optString("code"))
            json ?: throw IllegalStateException("The game server returned an invalid response")
        } finally { connection.disconnect() }
    }
}

/** Private session data encrypted with an Android Keystore key; never exported. */
class OnlineSessionVault(context: Context) {
    private val preferences = context.getSharedPreferences("online_session_v1", Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("rummyscore_online_session", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("rummyscore_online_session", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun read(): JSONObject? = runCatching {
        val encoded = preferences.getString("sealed", null) ?: return null
        val parts = encoded.split('.')
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        JSONObject(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)).toString(Charsets.UTF_8))
    }.getOrNull()
    fun write(data: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        val encode: (ByteArray) -> String = { Base64.encodeToString(it, Base64.NO_WRAP) }
        check(preferences.edit().putString("sealed", "${encode(cipher.iv)}.${encode(encrypted)}").commit()) { "Cannot save the private session on this device" }
    }
    fun clear() { check(preferences.edit().clear().commit()) { "Cannot clear the private session on this device" } }
}
