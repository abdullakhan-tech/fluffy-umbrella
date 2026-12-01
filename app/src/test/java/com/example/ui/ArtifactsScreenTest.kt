package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.domain.UiState
import com.example.ui.screens.ArtifactsScreen
import com.example.ui.theme.ZaytharTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h1800dp")
class ArtifactsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun artifactsScreen_generatesFromPromptAndSwitchesEditableSourceAndPreview() {
        var requestedPrompt = ""
        val toasts = mutableListOf<String>()

        composeRule.setContent {
            ZaytharTheme {
                ArtifactsScreen(
                    generationState = UiState.Idle,
                    onGenerateArtifact = { requestedPrompt = it },
                    onToast = { toasts += it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("artifact_prompt_input")
            .performScrollTo()
            .performTextInput("Build a personal task planner with add and complete actions.")
        composeRule.onNodeWithTag("generate_artifact_button")
            .performScrollTo()
            .performClick()
        assertEquals("Build a personal task planner with add and complete actions.", requestedPrompt)

        composeRule.onNodeWithTag("artifact_tab_source").performScrollTo().performClick()
        composeRule.onNodeWithTag("artifact_source_editor").assertIsDisplayed()
            .performTextInput("\n<!-- operator edit -->")
        composeRule.onNodeWithTag("artifact_tab_preview").performScrollTo().performClick()
        composeRule.onNodeWithTag("artifact_preview_container").assertIsDisplayed()

        composeRule.onNodeWithTag("artifact_restore_demo_button")
            .performScrollTo()
            .performClick()
        assertTrue(toasts.any { it.contains("demo restored") })
    }
}
