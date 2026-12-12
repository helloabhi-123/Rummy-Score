package com.rummyscore.app.online

import java.util.UUID

enum class CommandKind { CREATE_ROOM, ACTION }

/** Immutable bytes are saved before sending and reused for every confirmation attempt. */
data class PendingCommand(val kind: CommandKind, val roomCode: String, val playerId: String,
    val requestId: String, val body: String, val label: String) {
    init {
        require(UUID.fromString(requestId).toString() == requestId)
        require(playerId.isNotBlank() && body.length in 1..16384)
        require(kind == CommandKind.CREATE_ROOM || roomCode.matches(Regex("[A-Z2-9]{6}")))
        require(label.length in 1..40)
    }
}

data class SnapshotStamp(val roomCode: String, val playerId: String, val version: Int, val serverNow: Long)
object RecoveryRules {
    fun accepts(expectedCode: String, expectedPlayer: String, current: SnapshotStamp?, incoming: SnapshotStamp): Boolean {
        if (incoming.roomCode != expectedCode || incoming.playerId != expectedPlayer || incoming.version < 1) return false
        if (current == null || current.roomCode != incoming.roomCode || current.playerId != incoming.playerId) return true
        return incoming.version > current.version || (incoming.version == current.version && incoming.serverNow >= current.serverNow)
    }
    fun retryable(status: Int): Boolean = status == 408 || status == 429 || status >= 500
    fun retryDelayMs(attempt: Int): Long = (1000L shl attempt.coerceIn(0, 4)).coerceAtMost(15000L)
    fun remainingMillis(deadline: Long, serverNow: Long, elapsedSinceSnapshot: Long): Long =
        (deadline - serverNow - elapsedSinceSnapshot.coerceAtLeast(0)).coerceAtLeast(0)
}
