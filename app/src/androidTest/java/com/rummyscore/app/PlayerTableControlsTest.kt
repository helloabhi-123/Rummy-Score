package com.rummyscore.app

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rummyscore.app.online.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerTableControlsTest {
    @Test fun sixPlayerSeatsStayAboveTheHandAndInsideTheScreen() {
        val base=state()
        val room=base.room!!
        val opponents=(2..6).map { OnlineSeat("peer$it","Player $it",true,true,true,13,false,null,"queen") }
        compose.runOnUiThread { compose.activity.setContent { MaterialTheme {
            com.rummyscore.app.ui.components.ImmersiveGameWindow(true)
            ImmersiveRummyTable(base.copy(room=room.copy(players=listOf(room.players.first())+opponents)),
                {}, {}, {}, {}, {}, {}, {})
        } } }
        compose.waitForIdle()
        val screen=compose.onRoot().fetchSemanticsNode().boundsInRoot
        val handTop=compose.onAllNodes(hasContentDescription("copy ",substring=true)).fetchSemanticsNodes()
            .filter {it.boundsInRoot.width>1 && it.boundsInRoot.height>1}.minOf {it.boundsInRoot.top}
        val discardBounds=compose.onNodeWithContentDescription(cardLabel("1:C:7")).fetchSemanticsNode().boundsInRoot
        opponents.forEach {
            val bounds=compose.onNodeWithText(it.name,substring=false).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Seat overlaps the hand",bounds.bottom<handTop)
            assertTrue("Seat overlaps the draw/discard area",bounds.right<=discardBounds.left ||
                bounds.left>=discardBounds.right || bounds.bottom<discardBounds.top)
            assertTrue("Seat extends outside the screen",bounds.left>=screen.left && bounds.right<=screen.right)
        }
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        // Semantics may settle before SurfaceFlinger presents the replacement content.
        android.os.SystemClock.sleep(600)
        instrumentation.uiAutomation.takeScreenshot()?.let { image ->
            java.io.FileOutputStream(java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"teal-six-player.png")).use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            image.recycle()
        }
    }
    @Test fun handPositionsStayStableAcrossTurnUpdatesAndNewDraws() {
        val current=mutableStateOf(state())
        compose.runOnUiThread { compose.activity.setContent { MaterialTheme {
            ImmersiveRummyTable(current.value, {}, {}, {}, {}, {}, {}, {})
        } } }
        compose.waitForIdle()
        fun positions()=compose.onAllNodes(hasContentDescription("copy ",substring=true))
            .fetchSemanticsNodes().filter { it.boundsInRoot.width>1 }.associate {
                it.config[SemanticsProperties.ContentDescription].single() to it.boundsInRoot
            }
        val before=positions()
        assertTrue(before.isNotEmpty())
        compose.runOnUiThread { current.value=current.value.copy(busy=true) }
        assertEquals(before,positions())
        compose.runOnUiThread {
            val room=current.value.room!!
            current.value=current.value.copy(busy=false,room=room.copy(game=room.game!!.copy(
                hand=room.game!!.hand+"1:H:1",stage="discard")))
        }
        val after=positions()
        before.forEach { (card,bounds)->assertEquals("Existing card moved after drawing: $card",bounds,after[card]) }
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var previousOrientation = -1
    @Before fun landscape() {
        compose.runOnUiThread {
            previousOrientation = compose.activity.requestedOrientation
            compose.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(10000) { compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE }
    }
    @After fun restoreOrientation() { compose.runOnUiThread { compose.activity.requestedOrientation = previousOrientation } }
    private fun state(stage: String = "draw"): OnlineState {
        val seats = listOf(OnlineSeat("me", "Test owner", true, true, true, 13, false, null, "logo"),
            OnlineSeat("friend", "Test friend", true, true, true, 13, false, null, "queen"))
        val hand = (1..13).map { "0:S:$it" } + if(stage == "discard") listOf("1:H:1") else emptyList()
        val game = OnlineGame(hand, "1:H:5", 5, "1:C:7", 77, "me", stage, null)
        return OnlineState(room = OnlineRoom("ABC234", 1, "playing", "me", "me", seats, game),
            playerId = "me", name = "Test owner", connected = true)
    }
    private fun table(stage: String = "draw", moves: MutableList<JSONObject> = mutableListOf(),
        back: () -> Unit = {}, rooms: () -> Unit = {}, profile: () -> Unit = {}) {
        compose.runOnUiThread {
            compose.activity.setContent { MaterialTheme {
                ImmersiveRummyTable(state(stage), { moves.add(it) }, {}, {}, back, rooms, {}, profile)
            } }
        }
    }
    @Test fun practiceCanChooseAnotherModeWithoutDroppingAnActiveHand() {
        val actions = mutableListOf<JSONObject>()
        var openedScorekeeper = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                MaterialTheme {
                    val picking = androidx.compose.runtime.remember { mutableStateOf(false) }
                    ImmersiveRummyTable(
                        state(), { actions.add(it) }, {}, {}, {}, {}, {}, {},
                        practice = true, onChangeGame = { picking.value = true },
                    )
                    if (picking.value) com.rummyscore.app.practice.PracticeGamePicker(
                        unfinished = true,
                        onPractice = { picking.value = false },
                        onOnline = { picking.value = false },
                        onScorekeeper = { openedScorekeeper++; picking.value = false },
                        onDismiss = { picking.value = false },
                    )
                }
            }
        }
        compose.onNodeWithText("Change game").performClick()
        compose.onNodeWithText("Stay at table").performClick()
        compose.onNodeWithText("Draw closed").assertIsEnabled()
        compose.onNodeWithText("Change game").performClick()
        compose.onNodeWithText("Open scorekeeper").assertIsDisplayed().performClick()
        assertEquals(1, openedScorekeeper)
        assertTrue(actions.isEmpty())
    }

    @Test fun navigationAndRulesOpenTheirRelevantDestinations() {
        var profiles=0;var rooms=0;var backs=0
        table(profile={profiles++}, rooms={rooms++}, back={backs++})
        compose.onNodeWithContentDescription("Table settings").performClick();compose.onNodeWithText("Player profile").performScrollTo().performClick();assertEquals(1,profiles)
        compose.onNodeWithContentDescription("Rules").performClick()
        compose.onNodeWithText("Game rules").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithContentDescription("Table settings").performClick();compose.onNodeWithText("Return to rooms",substring=false).performScrollTo().performClick();compose.onNodeWithText("Stay").performClick();assertEquals(0,rooms)
        compose.onNodeWithContentDescription("Table settings").performClick();compose.onNodeWithText("Return to rooms",substring=false).performScrollTo().performClick();compose.onNodeWithText("Return to rooms", substring=false).performClick();assertEquals(1,rooms)
        compose.onNodeWithContentDescription("Back").performClick();assertEquals(1,backs)
    }
    @Test fun pilesAndDropDispatchOnlyTheChosenActions() {
        val moves=mutableListOf<JSONObject>();table(moves=moves)
        compose.onNodeWithText("Draw closed").performClick();assertEquals("closed",moves.last().getString("source"))
        compose.onNodeWithText("Pick discard").performClick();assertEquals("open",moves.last().getString("source"))
        compose.onNodeWithText("Show hand").assertIsNotEnabled()
        compose.onNodeWithText("Drop").performClick();compose.onNodeWithText("Cancel").performClick();assertEquals(2,moves.size)
        compose.onNodeWithText("Drop").performClick()
        compose.onAllNodesWithText("Drop", substring=false).onLast().performClick();assertEquals("drop",moves.last().getString("type"))
    }

    private fun dragTo(source: SemanticsNodeInteraction, target: SemanticsNodeInteraction, handCard: Boolean = false) {
        val bounds = source.fetchSemanticsNode().boundsInRoot
        val start = if (handCard) bounds.center.copy(x = bounds.left + bounds.width * .15f) else bounds.center
        val end = target.fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { swipe(start, end, durationMillis = 350) }
    }

    @Test fun dragPilesIntoHandOnlyDispatchesWhenReleasedOverHand() {
        val moves = mutableListOf<JSONObject>()
        table(moves = moves)
        val hand = compose.onNodeWithContentDescription("${cardLabel("0:S:13")}, Ungrouped, copy 1")
        val stock = compose.onNodeWithText("Draw closed")
        val discard = compose.onNodeWithText("Pick discard")
        dragTo(stock, compose.onNodeWithText("Show hand"))
        assertTrue(moves.isEmpty())
        dragTo(stock, hand)
        dragTo(discard, hand)
        assertEquals(listOf("closed", "open"), moves.map { it.getString("source") })
        assertTrue(moves.all { it.getString("type") == "draw" })
    }

    @Test fun draggingHandCardToDiscardUsesThatPhysicalCard() {
        val moves = mutableListOf<JSONObject>()
        table("discard", moves)
        val id = "1:H:1"
        dragTo(compose.onNodeWithContentDescription("${cardLabel(id)}, Ungrouped, copy 2"),
            compose.onNodeWithContentDescription(cardLabel("1:C:7")), handCard = true)
        assertEquals("discard", moves.single().getString("type"))
        assertEquals(id, moves.single().getString("cardId"))
    }
    @Test fun cardSelectionGroupingUngroupingSortAndDiscardWork() {
        val moves=mutableListOf<JSONObject>();table("discard",moves)
        compose.onNodeWithText("Discard").assertIsNotEnabled()
        compose.onNodeWithText("Drop").assertIsNotEnabled()
        val label = cardLabel("1:H:1")
        for(group in 1..4) {
            val from = if (group == 1) "Ungrouped" else "Group ${group - 1}"
            compose.onNodeWithContentDescription("$label, $from, copy 2").performClick()
            compose.onNodeWithText("Group (1)").performClick()
            compose.onNodeWithText("Group $group", substring=false).performClick()
            compose.onNodeWithContentDescription("$label, Group $group, copy 2").assertExists()
        }
        compose.onNodeWithContentDescription("$label, Group 4, copy 2").performClick()
        compose.onNodeWithText("Ungroup").performClick()
        compose.onNodeWithText("Sort by rank").performClick();compose.onNodeWithText("Sort by suit").assertExists()
        compose.onNodeWithContentDescription("$label, Ungrouped, copy 2").performClick()
        compose.onNodeWithText("Discard").performClick();assertEquals("discard",moves.single().getString("type"))
        assertEquals("1:H:1",moves.single().getString("cardId"))
    }
    @Test fun classicHandReordersAndKeepsMeldAndDiscardActions() {
        val moves = mutableListOf<JSONObject>()
        val initial = state("discard")
        val room = initial.room!!
        val hand = (1..11).map { "0:S:$it" }
        val classic = initial.copy(room = room.copy(classic = true, game = room.game!!.copy(hand = hand)))
        compose.runOnUiThread {
            compose.activity.setContent { MaterialTheme {
                ClassicTable(classic, { moves.add(it) }, {}, {}, {}, {}, {})
            } }
        }
        fun card(index: Int) = compose.onNodeWithContentDescription("${cardLabel(hand[index])}, Ungrouped, copy 1")
        val first = card(0).fetchSemanticsNode().boundsInRoot
        val third = card(2).fetchSemanticsNode().boundsInRoot
        val start = first.center.copy(x = first.left + first.width * .15f)
        compose.onRoot().performTouchInput {
            swipe(start, start.copy(x = start.x + third.center.x - first.center.x), durationMillis = 300)
        }
        assertTrue(card(0).fetchSemanticsNode().boundsInRoot.left > card(2).fetchSemanticsNode().boundsInRoot.left)
        assertTrue(moves.isEmpty())
        (0..2).forEach { card(it).performClick() }
        compose.onNodeWithText("Lay down meld").performScrollTo().performClick()
        assertEquals("meld", moves.single().getString("type"))
        val meld = moves.single().getJSONArray("cards")
        assertEquals(hand.take(3).toSet(), (0 until meld.length()).map(meld::getString).toSet())
        card(0).performScrollTo().performClick()
        card(1).performScrollTo().performClick()
        compose.onNodeWithText("Discard", substring = false).performScrollTo().performClick()
        assertEquals("discard", moves.last().getString("type"))
        assertEquals(hand[2], moves.last().getString("cardId"))
    }

    @Test fun profileDialogSavesPictureAndRejectsBlankName() {
        var savedAvatar="";var dismissed=false
        compose.runOnUiThread { compose.activity.setContent { MaterialTheme {
            PlayerProfileDialog(state(), {dismissed=true}) {_,avatar,done->savedAvatar=avatar;done()}
        } } }
        compose.onNodeWithText("Queen",substring=false).performScrollTo().performClick()
        compose.onNodeWithText("Save profile").performClick();assertEquals("queen",savedAvatar);assertTrue(dismissed)
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNodeWithText("Save profile").assertIsNotEnabled()
    }
    @Test fun showHandRequiresCompleteGroupsAndConfirmation() {
        val moves=mutableListOf<JSONObject>();table("discard",moves)
        val hand=(1..13).map { "0:S:$it" }
        for (cards in listOf(hand.take(6), hand.drop(6))) {
            for (id in cards) {
                compose.onNodeWithContentDescription("${cardLabel(id)}, Ungrouped, copy 1").performClick()
            }
            compose.onNodeWithText("Group (${cards.size})").performClick()
        }
        dragTo(compose.onNodeWithContentDescription("${cardLabel("1:H:1")}, Ungrouped, copy 2"),
            compose.onNodeWithText("Show hand"), handCard = true)
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(moves.isEmpty())
        compose.onNodeWithText("Penalty 0 / 80", substring = true).assertExists()
        compose.onNodeWithText("25 pts · 0 penalty").assertExists()
        compose.onNodeWithText("Show hand").performClick();compose.onNodeWithText("Declare",substring=false).performClick()
        assertEquals("declare",moves.single().getString("type"));assertEquals("1:H:1",moves.single().getString("cardId"))
        assertEquals(2,moves.single().getJSONArray("groups").length())
    }

    @Test fun multipleSelectionGroupRemovalAndDirectSwipesUseRealCards() {
        table("discard")
        val first="0:S:1"
        val second="0:S:2"
        val target="0:S:3"
        for(id in listOf(first,second,target)) {
            compose.onNodeWithContentDescription("${cardLabel(id)}, Ungrouped, copy 1").performClick()
        }
        val groupButton = compose.onNodeWithText("Group (3)")
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val button = groupButton.fetchSemanticsNode().boundsInRoot
        assertTrue(button.center.x > screen.center.x && button.top > screen.center.y)
        groupButton.performClick()
        compose.onAllNodesWithContentDescription("Group 1,",substring=true).assertCountEquals(3)
        compose.onNodeWithContentDescription("Ungroup G1").performClick()
        compose.onAllNodesWithContentDescription("Group 1,",substring=true).assertCountEquals(0)
        compose.onNodeWithContentDescription("${cardLabel(first)}, Ungrouped, copy 1").performClick()
        compose.onNodeWithContentDescription("${cardLabel(second)}, Ungrouped, copy 1").performClick()
        compose.onNodeWithText("Group (2)").performClick()
        compose.onNodeWithContentDescription("${cardLabel(target)}, Ungrouped, copy 1").performClick()
        compose.onNodeWithText("Group (1)").performClick()
        compose.onNodeWithText("Group 2").performClick()
        val sourceNode=compose.onNodeWithContentDescription("${cardLabel(first)}, Group 1, copy 1")
        val targetNode=compose.onNodeWithContentDescription("${cardLabel(target)}, Group 2, copy 1")
        targetNode.assertIsDisplayed()
        sourceNode.assertIsDisplayed()
        fun slide(source: SemanticsNodeInteraction, destination: SemanticsNodeInteraction) {
            val from = source.fetchSemanticsNode().boundsInRoot
            val to = destination.fetchSemanticsNode().boundsInRoot
            // Start on the exposed edge, as a player would on an overlapping card.
            val start = from.center.copy(x = from.left + from.width * .15f)
            val end = start.copy(x = start.x + to.center.x - from.center.x)
            compose.onRoot().performTouchInput { swipe(start, end, durationMillis = 250) }
        }
        slide(sourceNode, targetNode)
        val movedRight = compose.onNodeWithContentDescription("${cardLabel(first)}, Group 2, copy 1")
        assertTrue(movedRight.fetchSemanticsNode().boundsInRoot.left > targetNode.fetchSemanticsNode().boundsInRoot.left)
        val leftTarget = compose.onNodeWithContentDescription("${cardLabel(second)}, Group 1, copy 1")
        slide(movedRight, leftTarget)
        assertTrue(sourceNode.fetchSemanticsNode().boundsInRoot.left < leftTarget.fetchSemanticsNode().boundsInRoot.left)
        sourceNode.performClick()
        compose.onNodeWithText("Move right").performClick()
        compose.onNodeWithText("Move right").performClick()
        compose.onNodeWithContentDescription("${cardLabel(first)}, Group 2, copy 1").assertExists()
    }
}
