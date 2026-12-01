package com.localstudy.assistant.ui.screen.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.localstudy.assistant.ui.navigation.Destination
import com.localstudy.assistant.ui.theme.LocalStudyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeShowsStatsAndFeatureCards() {
        composeRule.setContent {
            LocalStudyTheme {
                HomeContent(
                    state = HomeUiState(
                        isLoading = false,
                        recordings = 3,
                        documents = 1,
                        quizzes = 0,
                    ),
                    onOpenFeature = {},
                )
            }
        }

        composeRule.onNodeWithText("LocalStudyAssistant").assertIsDisplayed()
        composeRule.onNodeWithText("Grabar una clase").assertIsDisplayed()
        composeRule.onNodeWithText("3").assertIsDisplayed()
    }

    @Test
    fun clickingAFeatureCardOpensItsDestination() {
        var opened: Destination? = null

        composeRule.setContent {
            LocalStudyTheme {
                HomeContent(
                    state = HomeUiState(isLoading = false),
                    onOpenFeature = { opened = it },
                )
            }
        }

        composeRule.onNodeWithText("Grabar una clase").performClick()

        assertEquals(Destination.Recorder, opened)
    }
}
