package com.rummyscore.app.online

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rummyscore.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

data class OnlineState(val room: OnlineRoom? = null, val playerId: String? = null, val name: String = "",
    val server: String = BuildConfig.ONLINE_SERVER_URL.ifBlank { if (BuildConfig.DEBUG) "http://10.0.2.2:8080" else "" },
    val savedRoom: String = "", val busy: Boolean = false, val connected: Boolean = false, val error: String? = null,
    val pendingAction: String? = null, val authExpired: Boolean = false, val avatar: String = "logo",
    val invitation: RoomInvitation? = null, val invitationId: Long = 0)

class OnlineViewModel(application: Application) : AndroidViewModel(application) {
    private val vault = OnlineSessionVault(application)
    private val mutable = MutableStateFlow(OnlineState(busy = true))
    val state = mutable.asStateFlow()
    private var token: String? = null
    private var pending: PendingCommand? = null
    private val delivery = Mutex()
    private var polling: Job? = null
    private var active = false
    private var roomMenu = false
    private var generation = 0L
    init {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { vault.read() }?.let { saved ->
                    val savedServer=saved.optString("server")
                    if (!BuildConfig.DEBUG && BuildConfig.ONLINE_SERVER_URL.isNotBlank() && savedServer != BuildConfig.ONLINE_SERVER_URL) return@let
                    OnlineClient(savedServer) // Validate a restored custom origin before using its credential.
                    token = saved.optString("token").takeIf { it.isNotBlank() }
                    mutable.value = mutable.value.copy(playerId = saved.optString("playerId").takeIf { it.isNotBlank() },
                        name = saved.optString("name"), avatar = saved.optString("avatar", "logo"), server = saved.optString("server", mutable.value.server), savedRoom = saved.optString("room"))
                    saved.optJSONObject("pending")?.let { p ->
                        val restored = PendingCommand(CommandKind.valueOf(p.getString("kind")), p.getString("roomCode"),
                            p.getString("playerId"), p.getString("requestId"), p.getString("body"), p.getString("label"))
                        check(restored.playerId == mutable.value.playerId &&
                            (restored.kind == CommandKind.CREATE_ROOM || restored.roomCode == mutable.value.savedRoom)) { "Saved move belongs to another room or session" }
                        pending = restored; mutable.value = mutable.value.copy(pendingAction = restored.label)
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutable.value = mutable.value.copy(error = "Could not restore the private session: ${error.message?.take(100)}") }
            finally { mutable.value = mutable.value.copy(busy = false); beginPolling() }
        }
    }
    private suspend fun persist() {
        val s = mutable.value
        val command = pending?.let { JSONObject().put("kind", it.kind.name).put("roomCode", it.roomCode)
            .put("playerId", it.playerId).put("requestId", it.requestId).put("body", it.body).put("label", it.label) }
        val saved = JSONObject().put("token", token).put("playerId", s.playerId).put("name", s.name).put("avatar", s.avatar)
            .put("server", s.server).put("room", s.savedRoom).put("pending", command ?: JSONObject.NULL)
        withContext(Dispatchers.IO) { vault.write(saved) }
    }
    private fun api() = OnlineClient(mutable.value.server)
    private fun noPending() = check(pending == null) { "A move is waiting for confirmation. Reconnect before changing rooms or sessions." }
    private fun stopPolling() { generation++; polling?.cancel(); polling = null }
    private fun accept(json: JSONObject, expectedCode: String = mutable.value.savedRoom) {
        val room = parseRoom(json)
        require(room.code == expectedCode && room.selfId == mutable.value.playerId) { "Game snapshot belongs to another room or player" }
        val current = mutable.value.room?.let { SnapshotStamp(it.code, it.selfId, it.version, it.serverNow) }
        if (RecoveryRules.accepts(expectedCode, mutable.value.playerId ?: "", current,
                SnapshotStamp(room.code, room.selfId, room.version, room.serverNow)))
            mutable.value = mutable.value.copy(room = room, name = room.players.first { it.id == room.selfId }.name,
                avatar = room.players.first { it.id == room.selfId }.avatar, savedRoom = room.code, connected = true, authExpired = false, error = null)
    }
    private suspend fun checkProtocol() {
        check(api().request("/health").optInt("protocol") == 2) { "Update the game server and app together before continuing" }
    }
    private fun task(work: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try { work() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                mutable.value = mutable.value.copy(error = error.message?.take(180) ?: "Unable to connect",
                    connected = if (error is OnlineApiException && !RecoveryRules.retryable(error.status) && error.status != 401) mutable.value.connected else false)
            } finally { mutable.value = mutable.value.copy(busy = false); beginPolling() }
        }
    }
    fun createSession(name: String, server: String) = task {
        noPending()
        require(name.trim().length in 1..24) { "Enter a player name of 1–24 characters" }
        if(!BuildConfig.DEBUG && BuildConfig.ONLINE_SERVER_URL.isNotBlank())
            require(server.trim()==BuildConfig.ONLINE_SERVER_URL) { "Use this build's configured game service" }
        check(OnlineClient(server.trim()).request("/health").optInt("protocol")==2) { "Update the server and app together" }
        val json = OnlineClient(server.trim()).request("/v1/sessions", body = JSONObject().put("name", name.trim()))
        check(json.optInt("protocol") == 2) { "Update the game server and app together before continuing" }
        stopPolling(); token = json.getString("token"); roomMenu = false
        mutable.value = mutable.value.copy(server = server.trim(), name = json.getString("name"), playerId = json.getString("playerId"), savedRoom = "", room = null, authExpired = false)
        persist()
    }
    fun createRoom(classic: Boolean = false) = task {
        delivery.withLock {
            noPending(); checkProtocol(); stopPolling(); roomMenu = false
            val id = UUID.randomUUID().toString()
            pending = PendingCommand(CommandKind.CREATE_ROOM, "", checkNotNull(mutable.value.playerId), id,
                JSONObject().put("requestId", id).apply { if (classic) put("rules", "classic-rum-v1") }.toString(), "create room")
            mutable.value = mutable.value.copy(pendingAction = "create room")
            persist() // Must succeed before the first mutation is sent.
        }
        confirmPending()
    }
    fun updateProfile(name: String, avatar: String, onSaved: () -> Unit) = task {
        noPending()
        stopPolling()
        val profile = api().request("/v1/profile", token, JSONObject().put("name", name.trim()).put("avatar", avatar))
        mutable.value = mutable.value.copy(name = profile.getString("name"), avatar = profile.getString("avatar"))
        persist()
        mutable.value.room?.code?.let { code -> accept(api().request("/v1/rooms/$code", token), code); persist() }
        onSaved()
    }
    fun joinRoom(code: String) = task {
        noPending()
        val normalized = code.trim().uppercase(java.util.Locale.ROOT)
        require(normalized.matches(Regex("[A-Z2-9]{6}"))) { "Enter a six-character room code" }
        val json = api().request("/v1/rooms/$normalized/join", token, JSONObject())
        stopPolling(); roomMenu = false; accept(json, normalized); persist()
    }
    fun action(move: JSONObject) = task {
        delivery.withLock {
            noPending(); checkProtocol()
            val room = mutable.value.room ?: return@withLock
            val id = UUID.randomUUID().toString()
            pending = PendingCommand(CommandKind.ACTION, room.code, room.selfId, id,
                JSONObject().put("requestId", id).put("version", room.version).put("action", move).toString(), move.getString("type"))
            mutable.value = mutable.value.copy(pendingAction = pending!!.label)
            persist()
        }
        confirmPending()
    }
    private suspend fun confirmPending() = delivery.withLock {
        val command = pending ?: return@withLock
        check(command.playerId == mutable.value.playerId) { "The saved move belongs to another session" }
        try {
            persist() // A failed disk write must never become an unrecorded network mutation.
            checkProtocol()
            val path = if (command.kind == CommandKind.CREATE_ROOM) "/v1/rooms" else "/v1/rooms/${command.roomCode}/actions"
            val json = api().request(path, token, JSONObject(command.body))
            if (json.optString("ackRequestId") != command.requestId) throw IOException("The server has not confirmed this move. Reconnecting…")
            if (json.optBoolean("closed") || json.optBoolean("left"))
                mutable.value = mutable.value.copy(room = null, savedRoom = "", connected = true, error = null)
            else accept(json, if (command.kind == CommandKind.CREATE_ROOM) json.getString("code") else command.roomCode)
            pending = null; mutable.value = mutable.value.copy(pendingAction = null)
            persist()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: OnlineApiException) {
            if (error.status == 401) {
                mutable.value = mutable.value.copy(authExpired = true, connected = false)
                throw error // An uncertain move is only abandoned after explicit session-end confirmation.
            }
            if (!RecoveryRules.retryable(error.status)) {
                pending = null; mutable.value = mutable.value.copy(pendingAction = null)
                if (error.status in listOf(403, 410)) mutable.value = mutable.value.copy(room = null, savedRoom = "", connected = false)
                persist()
                if (error.status == 409 && mutable.value.savedRoom.isNotBlank()) {
                    try { accept(api().request("/v1/rooms/${mutable.value.savedRoom}", token)) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Polling requests a fresh private snapshot. */ }
                }
            }
            throw error
        }
    }
    fun retryPending() = task { confirmPending() }
    fun setActive(value: Boolean) { active = value; if (value) beginPolling() else stopPolling() }
    private fun beginPolling() {
        if (!active || polling?.isActive == true || mutable.value.authExpired || (roomMenu && pending == null)) return
        val scope = generation
        polling = viewModelScope.launch {
            var failures = 0
            while (active && scope == generation && token != null && (pending != null || mutable.value.savedRoom.isNotEmpty())) {
                try {
                    confirmPending()
                    val code = mutable.value.savedRoom
                    if (code.isEmpty()) break
                    val version = mutable.value.room?.takeIf { it.code == code }?.version ?: -1
                    val json = api().request("/v1/rooms/$code?after=$version&wait=20", token)
                    if (scope != generation || code != mutable.value.savedRoom) continue
                    accept(json, code); failures = 0
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    mutable.value = mutable.value.copy(connected = false, error = error.message?.take(180) ?: "Connection lost. Reconnecting…")
                    if (error is OnlineApiException && error.status == 401) { mutable.value = mutable.value.copy(authExpired = true); break }
                    if (error is OnlineApiException && error.status in listOf(403, 410)) {
                        mutable.value = mutable.value.copy(room = null, savedRoom = ""); persist(); break
                    }
                    delay(RecoveryRules.retryDelayMs(failures++) + Random.nextLong(0, 250))
                }
            }
        }
    }
    fun forgetRoom() = task {
        noPending(); stopPolling(); roomMenu = true
        mutable.value = mutable.value.copy(room = null, connected = false); persist()
    }
    fun closeRoom() = action(JSONObject().put("type", "close"))
    fun resetSession() = task {
        check(pending == null || mutable.value.authExpired) { "Confirm the pending move before forgetting this session" }
        stopPolling(); token = null; pending = null; roomMenu = false
        withContext(Dispatchers.IO) { vault.clear() }; mutable.value = OnlineState()
    }
    fun dismissError() { mutable.value = mutable.value.copy(error = null) }
    fun receiveInvitation(value: String) {
        try {
            mutable.value=mutable.value.copy(invitation=parseRoomInvitation(value),invitationId=mutable.value.invitationId+1)
        } catch(error:Exception) {
            mutable.value=mutable.value.copy(error="This room invitation is invalid.")
        }
    }
    fun dismissInvitation() { mutable.value=mutable.value.copy(invitation=null) }
}
