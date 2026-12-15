package com.rummyscore.app

import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import java.util.Collections
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import com.rummyscore.domain.GameFormat
import com.rummyscore.domain.GamePreferences
import com.rummyscore.domain.ScoringEngine
import com.rummyscore.domain.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var app: RummyScoreApplication

    private fun openRoundReview() {
        val button=compose.onNodeWithText("Review & save round")
        button.performScrollTo()
        var previous: androidx.compose.ui.geometry.Rect?=null
        var settledAt=SystemClock.uptimeMillis()
        compose.waitUntil(10000) {
            val bounds=button.fetchSemanticsNode().boundsInRoot
            if(bounds!=previous) {
                previous=bounds
                settledAt=SystemClock.uptimeMillis()
            }
            SystemClock.uptimeMillis()-settledAt>=250
        }
        button.assertIsEnabled().performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Save round",substring=false)
                .fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
        }
    }

    @Before fun seedIsolatedSampleGame() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".benchmark")) { "UI tests require the isolated benchmark application." }
        app = context.applicationContext as RummyScoreApplication
        app.games.clear()
        app.games.create("Sample six-player game", GameFormat.POINTS, listOf("Asha", "Dev", "Mira", "Rohan", "Neha", "Arjun"), 80)
        app.settings.setTheme(ThemeMode.DARK)
        app.settings.setGamePreferences(GamePreferences())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        // A cold emulator can resume the activity before its Compose root is attached.
        instrumentation.waitForIdleSync()
        if (compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) {
            compose.activityRule.scenario.recreate()
        }
        compose.waitUntil(15000) {
            compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    @After fun clearOnlyIsolatedTestData() = runBlocking {
        if (::app.isInitialized) app.games.clear()
    }

    @Test fun sixPlayerRoundCanBeReviewedAndSaved() {
        compose.waitUntil(10000) { compose.onAllNodesWithText("Sample six-player game").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Sample six-player game").onFirst().performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Add round 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Add round 1").performScrollTo().performClick()
        // Select the explicit winner using the radio-button semantics.
        compose.onAllNodes(isSelectable()).onFirst().performScrollTo().performClick()
        val fields = compose.onAllNodes(hasSetTextAction() and isEnabled())
        compose.waitUntil(10000) { fields.fetchSemanticsNodes().size == 5 }
        for (index in 0..4) fields[index].performScrollTo().performTextInput("20")
        fields[4].performImeAction()
        openRoundReview()
        compose.onNodeWithText("Save round", substring = false).performClick()
        compose.waitUntil(10000) {
            runBlocking { app.games.games.first().single().roundCount == 1 }
        }
        compose.onNodeWithText("Rummy score table").performScrollTo().assertExists()
        compose.onNodeWithText("R1").assertExists()
        compose.onNodeWithContentDescription("Asha, round 1, 0 points").assertExists()
        compose.onNodeWithContentDescription("Asha, total 0 points").assertExists()
        compose.onNodeWithText("Add round 2").performScrollTo().assertExists()
    }

    @Test fun removalRequiresConfirmationAndCancelPreservesPlayers() {
        compose.waitUntil(10000) { compose.onAllNodesWithText("Sample six-player game").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Sample six-player game").onFirst().performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Remove Asha").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Remove Asha").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(6, runBlocking { app.games.games.first().single().playerCount })
        compose.onNodeWithContentDescription("Remove Asha").performClick()
        compose.onNodeWithText("Remove player", substring = false).performClick()
        compose.waitUntil(10000) { runBlocking { app.games.games.first().single().playerCount == 5 } }
        compose.onNodeWithContentDescription("Remove Asha").assertDoesNotExist()
    }

    @Test fun poolReentryShowsThirtyOneAndAddsPlayerToNextRound() {
        verifyPoolReentry(GameFormat.POOL_101, 50)
    }

    @Test fun pool201ReentryShowsThirtyOneAndAddsPlayerToNextRound() {
        verifyPoolReentry(GameFormat.POOL_201, 150)
    }

    private fun verifyPoolReentry(format: GameFormat, eliminatedPlayerScore: Int) {
        val id = runBlocking {
            val id = app.games.create("Pool re-entry example", format, listOf("AAA", "BBB", "CCC"), 150)
            val (a, b, c) = app.games.observeGame(id).first()!!.players.map { it.id }
            app.games.addRound(id, mapOf(a to 0, b to 30, c to 60), a, 1)
            app.games.addRound(id, mapOf(a to 20, b to 0, c to eliminatedPlayerScore), b, 2)
            id
        }
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Pool re-entry example").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Pool re-entry example").onFirst().performScrollTo().performClick()
        val reentry = compose.onNode(hasText("Re-entry") and hasClickAction())
        reentry.performScrollTo().performClick()
        compose.onNodeWithText("CCC will start round 3 with 31 points", substring = true).assertExists()
        compose.onNodeWithText("Confirm re-entry").performClick()
        compose.waitUntil(10000) { runBlocking { app.games.observeGame(id).first()!!.reentries.isNotEmpty() } }
        val reentryBadge = compose.onNodeWithContentDescription("CCC re-entered after round 2 at 31 points")
        reentryBadge.performScrollTo().performClick()
        compose.onNodeWithText("CCC · Re-entry history").assertIsDisplayed()
        compose.onNodeWithText("Starting score: 31 points").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithContentDescription("Switch to player cards").performScrollTo().performClick()
        reentryBadge.performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Add round 3").performScrollTo().performClick()
        compose.onAllNodesWithText("CCC", substring = false).onFirst().performScrollTo().assertExists()
        assertEquals(3, compose.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
    }

    @Test fun sampleWorkloadRecordsSaveLatencyMemoryAndScrollFrames() {
        val saveMs = mutableListOf<Double>()
        runBlocking {
            val id = app.games.games.first().single().id
            val players = app.games.observeGame(id).first()!!.players
            val scores = players.associate { it.id to if (it == players.first()) 0 else 10 }
            repeat(23) { index ->
                val start = SystemClock.elapsedRealtimeNanos()
                app.games.addRound(id, scores, players.first().id, index + 1)
                if (index >= 3) saveMs += (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
            }
            repeat(100) { index ->
                app.games.create("Sample history $index", GameFormat.POINTS, listOf("Sample A", "Sample B"), 80)
            }
        }
        compose.onNodeWithText("History", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val display = compose.activity.resources.displayMetrics
        fun scroll(up: Boolean) {
            val start = (display.heightPixels * if (up) 0.75 else 0.35).toInt()
            val end = (display.heightPixels * if (up) 0.35 else 0.75).toInt()
            val command = "input swipe ${display.widthPixels / 2} $start ${display.widthPixels / 2} $end 600"
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand(command)
            ).use { it.readBytes() }
            compose.waitForIdle()
        }
        // Warm the list, then measure real-time gestures in both directions.
        scroll(true)
        scroll(false)
        val frames = Collections.synchronizedList(mutableListOf<Double>())
        val handlerThread = HandlerThread("sample-frame-metrics").apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            frames.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0)
        }
        compose.activityRule.scenario.onActivity { it.window.addOnFrameMetricsAvailableListener(listener, Handler(handlerThread.looper)) }
        try {
            repeat(10) { scroll(it % 2 == 0) }
        } finally {
            compose.activityRule.scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
            handlerThread.quitSafely()
            handlerThread.join(5000)
        }
        val memory = Debug.MemoryInfo()
        Debug.getMemoryInfo(memory)
        val sortedSaves = saveMs.sorted()
        val sortedFrames = synchronized(frames) { frames.toList().sorted() }
        val frameMedian = sortedFrames.getOrNull(sortedFrames.size / 2)
        assertTrue("Too few rendered frames to assess scrolling: ${sortedFrames.size}", sortedFrames.size >= 30)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putString("stream", "\\nSAMPLE_METRICS non-debuggable unminified functional-test build; 6 players; 23 rounds; 101 games; save samples=20; save median ms=${sortedSaves[10]}; save max ms=${sortedSaves.last()}; total PSS KiB=${memory.totalPss}; scroll frames=${sortedFrames.size}; frame median ms=$frameMedian\\n")
        })
    }

    @Test fun historySearchAndNavigationSurviveActivityRecreation() {
        compose.onNodeWithText("History", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Search your games").performTextInput("Sample")
        compose.activityRule.scenario.recreate()
        compose.onNode(hasSetTextAction()).assertTextContains("Sample")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sample six-player game"))
        compose.onNodeWithText("Sample six-player game").assertIsDisplayed()
    }

    @Test fun themeChangesPreserveStoredGames() {
        compose.onNodeWithText("Settings", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Light").performScrollTo()
        runBlocking { app.settings.setTheme(ThemeMode.LIGHT) }
        compose.waitForIdle()
        compose.onNodeWithText("Light").assertExists()
        runBlocking { app.settings.setTheme(ThemeMode.DARK) }
        compose.waitForIdle()
        assertEquals(1, runBlocking { app.games.games.first().size })
    }

    @Test fun homeTitleAndPrimaryActionRemainReadable() {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("RummyScore").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Toolbar text layout was not available", layouts.isNotEmpty())
        val title = layouts.single()
        assertFalse("Toolbar title clips: size=${title.size}, width=${title.didOverflowWidth}, height=${title.didOverflowHeight}", title.hasVisualOverflow)
        compose.onNodeWithText("Create new game").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Game name").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Start game").performScrollTo().assertIsDisplayed()
    }

    @Test fun twoAndSixPlayerGamesCanBeCreatedThroughTheForm() {
        for (count in listOf(2, 6)) {
            compose.onNodeWithText("Create new game").performScrollTo().performClick()
            compose.onNodeWithText("Game name").performTextInput("Sample form $count")
            compose.onNodeWithText("Game name").performImeAction()
            repeat(count - 2) {
                compose.onNodeWithText("Add player").performScrollTo().performClick()
            }
            for (number in 1..count) {
                compose.onNodeWithText("Player $number").performScrollTo().performTextInput("Sample player $number")
            }
            compose.onNodeWithText("Player $count").performImeAction()
            compose.onNodeWithText("Start game").performScrollTo().performClick()
            compose.waitUntil(10000) {
                runBlocking { app.games.games.first().any { it.name == "Sample form $count" && it.playerCount == count } }
            }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Add round 1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Add round 1").performScrollTo().assertExists()
            compose.onNodeWithContentDescription("Back").performClick()
        }
    }

    @Test fun savedRoundCanBeCorrectedDeletedCompletedAndReopened() {
        val id = runBlocking {
            val created = app.games.create("Sample corrections", GameFormat.POINTS, listOf("Sample A", "Sample B"), 80)
            val players = app.games.observeGame(created).first()!!.players
            app.games.addRound(created, mapOf(players[0].id to 0, players[1].id to 20), players[0].id, 1)
            created
        }
        compose.waitUntil(10000) { compose.onAllNodesWithText("Sample corrections").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Sample corrections").onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Manage saved rounds").performScrollTo().performClick()
        compose.onNodeWithText("Edit round 1", substring = false).performClick()
        compose.onNode(hasSetTextAction() and isEnabled()).performScrollTo().performTextReplacement("35")
        compose.onNode(hasSetTextAction() and isEnabled()).performImeAction()
        openRoundReview()
        compose.onNodeWithText("Save round", substring = false).performClick()
        compose.waitUntil(10000) { runBlocking { app.games.observeGame(id).first()!!.rounds.single().scores.values.contains(35) } }
        compose.onNodeWithText("Finish game").performScrollTo().performClick()
        compose.onNode(hasText("Finish game") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(10000) { runBlocking { app.games.observeGame(id).first()!!.completed } }
        compose.onNodeWithText("Game completed",substring=false).assertExists()
        compose.onNodeWithText("Close Popup").performScrollTo().performClick()
        compose.onNodeWithText("Manage saved rounds").assertDoesNotExist()
        compose.onNodeWithText("Reopen game").performScrollTo().performClick()
        compose.onNodeWithText("Reopen", substring = false).performClick()
        compose.waitUntil(10000) { runBlocking { !app.games.observeGame(id).first()!!.completed } }
        compose.onNodeWithText("Manage saved rounds").performScrollTo().performClick()
        compose.onNodeWithText("Delete round 1", substring = false).performClick()
        compose.onNodeWithText("Delete round", substring = false).performClick()
        compose.waitUntil(10000) { runBlocking { app.games.observeGame(id).first()!!.rounds.isEmpty() } }
        assertTrue(runBlocking { ScoringEngine.standings(app.games.observeGame(id).first()!!).all { it.total == 0 } })
        compose.onNodeWithText("Add round 1").performScrollTo().assertExists()
    }

    @Test fun pool101And201ExcludeEliminatedPlayersFromTheNextRound() {
        for (format in listOf(GameFormat.POOL_101, GameFormat.POOL_201)) {
            val name = "Sample ${format.label}"
            val id = runBlocking {
                val created = app.games.create(name, format, listOf("Pool A", "Pool B", "Pool C"), 1000)
                val players = app.games.observeGame(created).first()!!.players
                app.games.addRound(created, mapOf(players[0].id to 0, players[1].id to format.poolLimit!!, players[2].id to 10), players[0].id, 1)
                created
            }
            compose.waitUntil(10000) { compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText(name).onFirst().performScrollTo().performClick()
            compose.onNodeWithText("Add round 2").performScrollTo().performClick()
            compose.onNodeWithText("Pool B", substring = false).assertDoesNotExist()
            compose.onAllNodes(isSelectable()).onFirst().performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and isEnabled()).performScrollTo().performTextInput("15")
            compose.onNode(hasSetTextAction() and isEnabled()).performImeAction()
            openRoundReview()
            compose.onNodeWithText("Save round", substring = false).performClick()
            compose.waitUntil(10000) { runBlocking { app.games.observeGame(id).first()!!.rounds.size == 2 } }
            val saved = runBlocking { app.games.observeGame(id).first()!! }
            assertEquals(2, saved.rounds.last().scores.size)
            assertEquals(25, ScoringEngine.standings(saved).first { it.player.name == "Pool C" }.total)
            compose.onNodeWithContentDescription("Back").performClick()
        }
    }
}
