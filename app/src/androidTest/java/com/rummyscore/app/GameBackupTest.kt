package com.rummyscore.app

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.data.RoomGameRepository
import com.rummyscore.data.RummyScoreDatabase
import com.rummyscore.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GameBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sample() = Game(
        "source", "Sample \"backup\"", GameFormat.CUSTOM,
        listOf(Player("uuid-a", "आशा", 0), Player("uuid-b", "Sample B", 3), Player("uuid-c", "Sample C", 5)),
        listOf(Round(1, mapOf("uuid-a" to 0, "uuid-b" to 20, "uuid-c" to 40), "uuid-a")),
        createdAt = 123456789, completed = true, maxScore = 80, customPoolLimit = 101
    )

    @Test fun poolReentrySurvivesBackupAndRestore() = runBlocking {
        assertReentryBackupRoundTrip(GameFormat.POOL_101)
    }

    @Test fun pool201ReentrySurvivesBackupAndRestore() = runBlocking {
        assertReentryBackupRoundTrip(GameFormat.POOL_201)
    }

    @Test fun customPoolReentrySurvivesBackupAndRestore() = runBlocking {
        assertReentryBackupRoundTrip(GameFormat.CUSTOM, customLimit = 150)
    }

    private suspend fun assertReentryBackupRoundTrip(format: GameFormat, customLimit: Int? = null) {
        val limit = checkNotNull(customLimit ?: format.poolLimit)
        val database = Room.inMemoryDatabaseBuilder(context, RummyScoreDatabase::class.java).build()
        try {
            val game = sample().copy(format = format, customPoolLimit = customLimit, completed = false, maxScore = limit,
                rounds = listOf(
                    Round(1, mapOf("uuid-a" to 0, "uuid-b" to 30, "uuid-c" to 60), "uuid-a"),
                    Round(2, mapOf("uuid-a" to 20, "uuid-b" to 0, "uuid-c" to (limit - 60)), "uuid-b")
                ))
            val repository = RoomGameRepository(database)
            val originalId = repository.restoreGame(game)
            val (a, b, c) = repository.observeGame(originalId).first()!!.players.map { it.id }
            repository.reenterPlayer(originalId, c, 31)
            repository.addRound(originalId, mapOf(a to 0, b to 5, c to 7), a, 3)
            val original = repository.observeGame(originalId).first()!!
            val decoded = GameBackup.decode(GameBackup.encode(original))
            val restored = repository.observeGame(repository.restoreGame(decoded)).first()!!
            val returned = restored.players.last().id
            assertEquals(limit, restored.poolLimit)
            assertEquals(PoolReentry(returned, 2, 31), restored.reentries.single())
            val standing = ScoringEngine.standings(restored).single { it.player.id == returned }
            assertEquals(38, standing.total)
            assertNull(standing.eliminatedRound)
        } finally {
            database.close()
        }
    }

    @Test fun exportedFileRestoresAnIndependentCopyWithoutChangingOriginal() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, RummyScoreDatabase::class.java).build()
        val file = File.createTempFile("backup-roundtrip-", ".json", context.cacheDir)
        try {
            val repository = RoomGameRepository(database)
            val originalId = repository.restoreGame(sample())
            val original = repository.observeGame(originalId).first()!!
            val uri = Uri.fromFile(file)
            GameBackup.write(context.contentResolver, uri, original)
            val restoredId = repository.restoreGame(GameBackup.read(context.contentResolver, uri))
            val restored = repository.observeGame(restoredId).first()!!
            assertNotEquals(originalId, restoredId)
            assertEquals(original, repository.observeGame(originalId).first())
            assertEquals(2, repository.games.first().size)
            assertEquals(original.players.map { it.name to it.color }, restored.players.map { it.name to it.color })
            assertTrue(restored.players.none { copy -> original.players.any { it.id == copy.id } })
            assertEquals(original.name, restored.name)
            assertEquals(original.createdAt, restored.createdAt)
            assertEquals(original.completed, restored.completed)
            assertEquals(original.customPoolLimit, restored.customPoolLimit)
            assertEquals(original.rulesVersion, restored.rulesVersion)
            assertEquals(original.maxScore, restored.maxScore)
            assertEquals(listOf(0, 20, 40), ScoringEngine.standings(restored).map { it.total })
            assertEquals(restored.players.first().id, restored.rounds.single().winnerId)
        } finally {
            database.close()
            file.delete()
        }
    }

    @Test fun allFormatsAndEliminatedPlayerAbsencesRoundTrip() {
        for (format in GameFormat.entries) {
            val limit = format.poolLimit ?: 77
            val game = sample().copy(format = format, maxScore = 1000,
                customPoolLimit = if (format == GameFormat.CUSTOM) limit else null,
                rounds = listOf(
                    Round(1, mapOf("uuid-a" to 0, "uuid-b" to limit, "uuid-c" to 10), "uuid-a")
                ))
            val decoded = GameBackup.decode(GameBackup.encode(game))
            ScoringEngine.validateHistory(decoded, decoded.rounds)
            assertEquals(format, decoded.format)
            assertEquals(game.poolLimit, decoded.poolLimit)
            assertEquals(ScoringEngine.standings(game).map { it.total }, ScoringEngine.standings(decoded).map { it.total })
            if (game.poolLimit != null) {
                val next = game.copy(rounds = game.rounds + Round(2, mapOf("uuid-a" to 0, "uuid-c" to 20), "uuid-a"))
                val replayed = GameBackup.decode(GameBackup.encode(next))
                assertEquals(setOf("0", "2"), replayed.rounds.last().scores.keys)
                assertEquals(1, ScoringEngine.standings(replayed).first { it.player.id == "1" }.eliminatedRound)
            }
        }
    }

    @Test fun oldVersionOneFilesWithoutColorsStillImport() {
        val bytes = GameBackup.encode(sample()).decodeToString().replace("\"playerColors\":[0,3,5],", "")
        assertEquals(listOf(0, 1, 2), GameBackup.decode(bytes.encodeToByteArray()).players.map { it.color })
    }

    @Test fun malformedUnsupportedAndOversizedBackupsAreRejected() {
        val valid = GameBackup.encode(sample()).decodeToString()
        val invalid = listOf(
            "{}", "{", valid + "{}",
            valid.replace("\"version\":1", "\"version\":2"),
            valid.replace("\"playerColors\":[0,3,5]", "\"playerColors\":[0,3,9]"),
            valid.replace("\"playerColors\":[0,3,5]", "\"playerColors\":\"invalid\"")
        )
        invalid.forEach { assertTrue(runCatching { GameBackup.decode(it.encodeToByteArray()) }.isFailure) }
        assertTrue(runCatching { GameBackup.decode(byteArrayOf(0xC3.toByte())) }.isFailure)
        assertTrue(runCatching { GameBackup.decode(ByteArray(4 * 1024 * 1024 + 1)) }.isFailure)
    }

    @Test fun invalidScoreHistoryDoesNotInsertAnyGames() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, RummyScoreDatabase::class.java).build()
        try {
            val repository = RoomGameRepository(database)
            val id = repository.restoreGame(sample())
            val original = repository.observeGame(id).first()!!
            val invalid = GameBackup.encode(sample()).decodeToString().replace("\"1\":20", "\"1\":999")
            assertTrue(runCatching { repository.restoreGame(GameBackup.decode(invalid.encodeToByteArray())) }.isFailure)
            assertEquals(listOf(id), repository.games.first().map { it.id })
            assertEquals(original, repository.observeGame(id).first())
        } finally { database.close() }
    }
}
