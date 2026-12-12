package com.rummyscore.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rummyscore.app.online.cardLabel
import com.rummyscore.app.practice.PracticeGame
import com.rummyscore.app.practice.PracticeMenu
import com.rummyscore.app.practice.PracticeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticeMenuTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun completedHandCanBeReviewedInPortraitAndLandscape() {
        val hand = (1..13).map { "0:S:$it" }
        val game = PracticeGame("menu-result", emptyList(), hand, emptyList(), emptyList(), "0:H:4",
            winner = "you", penalty = 8, reason = "Valid declaration")
        val originalOrientation = compose.activity.requestedOrientation
        var started = 0
        var reviewed = 0
        try {
            compose.runOnUiThread {
                compose.activity.setContent {
                    PracticeMenu(PracticeState(balance = 1008, change = 8, game = game),
                        {}, { started++ }, {}, {}, { reviewed++ }, {})
                }
            }
            for ((request, orientation) in listOf(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT to Configuration.ORIENTATION_PORTRAIT,
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE to Configuration.ORIENTATION_LANDSCAPE,
            )) {
                compose.runOnUiThread { compose.activity.requestedOrientation = request }
                compose.waitUntil(15000) { compose.activity.resources.configuration.orientation == orientation }
                compose.onNodeWithText("You win").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Valid declaration · 8 penalty points").assertExists()
                compose.onNodeWithText("+8", substring = false).assertExists()
                hand.forEach { card ->
                    compose.onNodeWithContentDescription(cardLabel(card)).performScrollTo().assertIsDisplayed()
                }
                compose.onNodeWithText("View completed table").performScrollTo().performClick()
                compose.onNodeWithText("Start practice hand").performScrollTo().performClick()
            }
            assertEquals(2, started)
            assertEquals(2, reviewed)
        } finally {
            compose.runOnUiThread { compose.activity.requestedOrientation = originalOrientation }
        }
    }
}
