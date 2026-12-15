package com.rummyscore.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.domain.GameFormat
import com.rummyscore.domain.ScoringEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameRepositoryTest {
    @Test fun poolReentryResumesAnAutomaticallyCompletedGame() = runBlocking {
        withRepository { _, repository ->
            val id = repository.create("Re-entry", GameFormat.POOL_101, listOf("A", "B", "C"), 150)
            val (a, b, c) = repository.observeGame(id).first()!!.players.map { it.id }
            repository.addRound(id, mapOf(a to 0, b to 101, c to 101), a, 1)
            assertTrue(repository.observeGame(id).first()!!.completed)
            repository.reenterPlayer(id, b, 1)
            val resumed = repository.observeGame(id).first()!!
            assertFalse(resumed.completed)
            assertEquals(101, resumed.rounds.single().scores[b])
            assertEquals(1, ScoringEngine.standings(resumed).first { it.player.id == b }.total)
            assertTrue(runCatching { repository.reenterPlayer(id, c, 1) }.isFailure)
            repository.reenterPlayer(id, c, 2)
            val bothReturned = repository.observeGame(id).first()!!
            assertEquals(listOf(1, 2), bothReturned.reentries.map { it.startingTotal })
            assertTrue(runCatching { repository.changeRound(bothReturned, 1, null) }.isFailure)
            repository.addRound(id, mapOf(a to 0, b to 100, c to 10), a, 2)
            val next = repository.observeGame(id).first()!!
            assertEquals(2, ScoringEngine.standings(next).first { it.player.id == b }.eliminatedRound)
            assertEquals(13, ScoringEngine.reentryStartingTotal(next))
        }
    }

    @Test fun finalPoolRoundCompletesAtomicallyAndReopenAllowsCorrection() = runBlocking {
        withRepository { _,repository ->
            val id=repository.create("Automatic pool",GameFormat.POOL_101,listOf("A","B"),150)
            val players=repository.observeGame(id).first()!!.players
            repository.addRound(id,mapOf(players[0].id to 0,players[1].id to 101),players[0].id,1)
            val finished=repository.observeGame(id).first()!!
            assertTrue(finished.completed)
            assertEquals(players[0].id,ScoringEngine.leaders(finished).single().player.id)
            repository.setCompleted(id,false)
            val reopened=repository.observeGame(id).first()!!
            repository.changeRound(reopened,1,reopened.rounds.single().copy(scores=mapOf(players[0].id to 0,players[1].id to 20)))
            assertFalse(repository.observeGame(id).first()!!.completed)
        }
    }
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val migrations = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), RummyScoreDatabase::class.java
    )

    private suspend fun withRepository(test: suspend (RummyScoreDatabase, RoomGameRepository) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(context, RummyScoreDatabase::class.java).build()
        try { test(database, RoomGameRepository(database)) }
        finally { database.close() }
    }

    @Test fun roundIsAtomicAndStaleSubmissionsAreRejected() = runBlocking {
        withRepository { db, repository ->
            val id = repository.create("Sample atomic test", GameFormat.POINTS, listOf("A", "B"), 80)
            val players = db.games().find(id)!!.players.sortedBy { it.position }
            val scores = mapOf(players[0].id to 0, players[1].id to 20)
            assertTrue(runCatching { repository.addRound(id, scores + (players[1].id to 81), players[0].id, 1) }.isFailure)
            assertTrue(db.games().find(id)!!.rounds.isEmpty())
            val results = List(2) {
                async(Dispatchers.IO) { runCatching { repository.addRound(id, scores, players[0].id, 1) }.isSuccess }
            }.awaitAll()
            assertEquals(1, results.count { it })
            val stored = db.games().find(id)!!
            assertEquals(1, stored.rounds.size)
            assertEquals(2, stored.rounds.single().scores.size)
            assertTrue(runCatching { repository.addRound(id, scores, players[0].id, 1) }.isFailure)
            assertEquals(1, repository.games.first().single().roundCount)
        }
    }

    @Test fun crossGamePlayersAndInvalidRemovalAreRejected() = runBlocking {
        withRepository { db, repository ->
            val id = repository.create("Sample removal test", GameFormat.POINTS, listOf("A", "B", "C"), 80)
            val other = repository.create("Sample other test", GameFormat.POINTS, listOf("D", "E"), 80)
            val players = db.games().find(id)!!.players.sortedBy { it.position }
            val outsider = db.games().find(other)!!.players.first().id
            assertTrue(runCatching {
                repository.addRound(id, mapOf(players[0].id to 0, players[1].id to 20, outsider to 10), players[0].id, 1)
            }.isFailure)
            repository.removePlayer(id, players[2].id)
            assertEquals(listOf(players[0].id, players[1].id), db.games().find(id)!!.players.sortedBy { it.position }.map { it.id })
            assertTrue(runCatching { repository.removePlayer(id, players[1].id) }.isFailure)
            repository.addRound(id, mapOf(players[0].id to 0, players[1].id to 20), players[0].id, 1)
            assertTrue(runCatching { repository.removePlayer(id, players[0].id) }.isFailure)
            assertEquals(2, db.games().find(other)!!.players.size)
            repository.delete(id)
            assertNull(db.games().find(id))
            assertNotNull(db.games().find(other))
        }
    }

    @Test fun completeReopenAndPoolEligibilityRemainConsistent() = runBlocking {
        withRepository { db, repository ->
            val id = repository.create("Sample pool test", GameFormat.POOL_101, listOf("A", "B", "C"), 1000)
            val p = db.games().find(id)!!.players.sortedBy { it.position }
            repository.addRound(id, mapOf(p[0].id to 0, p[1].id to 101, p[2].id to 10), p[0].id, 1)
            assertTrue(runCatching { repository.addRound(id, mapOf(p[0].id to 0, p[1].id to 1, p[2].id to 10), p[0].id, 2) }.isFailure)
            repository.setCompleted(id, true)
            assertTrue(runCatching { repository.addRound(id, mapOf(p[0].id to 0, p[2].id to 10), p[0].id, 2) }.isFailure)
            repository.setCompleted(id, false)
            repository.addRound(id, mapOf(p[0].id to 0, p[2].id to 10), p[0].id, 2)
            val game = repository.observeGame(id).first()!!
            assertEquals(20, ScoringEngine.standings(game).first { it.player.id == p[2].id }.total)
            assertEquals(2, game.rounds.size)
        }
    }

    @Test fun conflictsLeaveRoundsIntactAndValidCorrectionsPersist() = runBlocking {
        withRepository { _, repository ->
            val id = repository.create("Pool", GameFormat.POOL_101, listOf("A", "B", "C"), 150)
            fun scores(a: String, b: String, c: String) = mapOf(a to 0, b to 101, c to 10)
            val (a, b, c) = repository.observeGame(id).first()!!.players.map { it.id }
            repository.addRound(id, scores(a, b, c), a, 1)
            repository.addRound(id, mapOf(a to 25, c to 0), c, 2)
            val saved = repository.observeGame(id).first()!!
            val revised = saved.rounds.first().copy(scores = scores(a, b, c) + (b to 100))
            assertTrue(runCatching { repository.changeRound(saved, 1, revised) }.isFailure)
            assertTrue(runCatching { repository.changeRound(saved, 1, null) }.isFailure)
            assertEquals(saved, repository.observeGame(id).first())
            repository.changeRound(saved, 2, null)
            assertTrue(runCatching { repository.changeRound(saved, 1, revised) }.isFailure)
            val current = repository.observeGame(id).first()!!
            repository.changeRound(current, 1, revised)
            val changed = repository.observeGame(id).first()!!
            assertEquals(100, changed.rounds.single().scores.getValue(b))
            assertNull(ScoringEngine.standings(changed).first { it.player.id == b }.eliminatedRound)
        }
    }

    @Test fun restoreCopiesGamesAndRejectsInvalidHistory() = runBlocking {
        withRepository { _, repository ->
            val id = repository.create("Original", GameFormat.CUSTOM, listOf("A", "B"), 100, 101)
            val game = repository.observeGame(id).first()!!
            val (winner, other) = game.players.map { it.id }
            repository.addRound(id, mapOf(winner to 0, other to 40), winner, 1)
            val original = repository.observeGame(id).first()!!
            val copy = repository.observeGame(repository.restoreGame(original)).first()!!
            assertNotEquals(id, copy.id)
            assertTrue(copy.players.none { player -> original.players.any { it.id == player.id } })
            assertEquals(101, copy.poolLimit)
            assertEquals(listOf(0, 40), ScoringEngine.standings(copy).map { it.total })
            assertTrue(runCatching { repository.restoreGame(original.copy(maxScore = 1)) }.isFailure)
            assertEquals(2, repository.games.first().size)
            assertEquals(original, repository.observeGame(id).first())
        }
    }

    @Test fun exportedVersionOneDatabaseOpensWithoutLosingData() = runBlocking {
        val name = "version-one-preservation-test.db"
        context.deleteDatabase(name)
        try {
            migrations.createDatabase(name, 1).apply {
                execSQL("INSERT INTO games VALUES ('legacy', 'Sample legacy', 'POINTS', 1, 0, 80)")
                execSQL("INSERT INTO players VALUES ('a', 'legacy', 'A', 0, 0)")
                execSQL("INSERT INTO players VALUES ('b', 'legacy', 'B', 1, 1)")
                execSQL("INSERT INTO rounds VALUES ('r', 'legacy', 1, 'a')")
                execSQL("INSERT INTO scores VALUES ('r', 'a', 0)")
                execSQL("INSERT INTO scores VALUES ('r', 'b', 25)")
                close()
            }
            val database = Room.databaseBuilder(context, RummyScoreDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
            try {
                val game = RoomGameRepository(database).observeGame("legacy").first()!!
                assertEquals(2, game.players.size)
                assertEquals(25, ScoringEngine.standings(game).last().total)
                assertEquals(1, game.rounds.size)
            } finally { database.close() }
            val reopened = Room.databaseBuilder(context, RummyScoreDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
            try { assertEquals(1, reopened.games().find("legacy")!!.rounds.size) }
            finally { reopened.close() }
        } finally { context.deleteDatabase(name) }
    }
}
