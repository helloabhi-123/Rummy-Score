package com.rummyscore.app

import com.rummyscore.app.online.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class OnlineRecoveryRulesTest {
    private val current = SnapshotStamp("ABC234", "me", 10, 10000)
    @Test fun delayedAndWrongScopeSnapshotsCannotReplaceTheCurrentHand() {
        assertFalse(RecoveryRules.accepts("ABC234", "me", current, current.copy(version = 9, serverNow = 11000)))
        assertFalse(RecoveryRules.accepts("ABC234", "me", current, current.copy(serverNow = 9999)))
        assertFalse(RecoveryRules.accepts("ABC234", "me", current, current.copy(roomCode = "DEF567", version = 20)))
        assertFalse(RecoveryRules.accepts("ABC234", "me", current, current.copy(playerId = "other", version = 20)))
        assertTrue(RecoveryRules.accepts("ABC234", "me", current, current.copy(serverNow = 10001)))
        assertTrue(RecoveryRules.accepts("ABC234", "me", current, current.copy(version = 11, serverNow = 9000)))
    }
    @Test fun onlyTemporaryHttpFailuresAreAutomaticallyRetried() {
        listOf(408, 429, 500, 502, 503).forEach { assertTrue(RecoveryRules.retryable(it)) }
        listOf(400, 401, 403, 404, 409, 410, 422).forEach { assertFalse(RecoveryRules.retryable(it)) }
        assertEquals(listOf(1000L,2000L,4000L,8000L,15000L,15000L), (0..5).map(RecoveryRules::retryDelayMs))
    }
    @Test fun countdownUsesServerSnapshotAndMonotonicElapsedTime() {
        assertEquals(45000L, RecoveryRules.remainingMillis(70000, 10000, 15000))
        assertEquals(0L, RecoveryRules.remainingMillis(70000, 10000, 80000))
        assertEquals(60000L, RecoveryRules.remainingMillis(70000, 10000, -5))
    }
    @Test fun immutableCommandRetainsIdentityAndBytesForReplay() {
        val id = UUID.randomUUID().toString()
        val command = PendingCommand(CommandKind.ACTION,"ABC234","me",id,"{\"requestId\":\"$id\"}","draw")
        assertEquals(command, command.copy())
        assertEquals(id, command.copy().requestId)
        assertThrows(IllegalArgumentException::class.java) { command.copy(roomCode = "wrong") }
        assertThrows(IllegalArgumentException::class.java) { command.copy(requestId = "new-id") }
    }
}
