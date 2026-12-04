package com.rummyscore.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.domain.GameFormat
import com.rummyscore.domain.ScoringEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run prepare and verify in separate instrumentation processes, with a force-stop between them. */
@RunWith(AndroidJUnit4::class)
class OfflineRestartTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun savedGameSurvivesOfflineProcessRestart() {
        val phase = InstrumentationRegistry.getArguments().getString("restartPhase")
        assumeTrue("Requires the external force-stop workflow", phase == "prepare" || phase == "verify")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".benchmark"))
        val app = context.applicationContext as RummyScoreApplication
        val name = "Sample offline restart"
        if (phase == "prepare") {
            runBlocking {
                app.games.games.first().filter { it.name == name }.forEach { app.games.delete(it.id) }
                val id = app.games.create(name, GameFormat.POINTS, listOf("Offline A", "Offline B"), 80)
                val players = app.games.observeGame(id).first()!!.players
                app.games.addRound(id, mapOf(players[0].id to 0, players[1].id to 42), players[0].id, 1)
            }
        }
        val summary = runBlocking { app.games.games.first().single { it.name == name } }
        val game = runBlocking { app.games.observeGame(summary.id).first()!! }
        assertEquals(1, game.rounds.size)
        assertEquals(listOf(0, 42), ScoringEngine.standings(game).map { it.total })
        compose.waitUntil(10000) { compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(name).onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Add round 2").performScrollTo().assertExists()
        if (phase == "verify") runBlocking { app.games.delete(summary.id) }
    }
}
