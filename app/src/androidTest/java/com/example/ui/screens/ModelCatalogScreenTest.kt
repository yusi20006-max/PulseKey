package com.example.ui.screens

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ModelCatalogScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun catalogGroupsModelsAndMarksAccountAvailabilityAsUnknown() {
        composeRule.setContent {
            MyApplicationTheme {
                ModelCatalogScreen(
                    selectedProvider = "OpenAI",
                    selectedModel = null,
                    onBack = {},
                    onSelectModel = {}
                )
            }
        }

        composeRule.onNodeWithText("Model catalog").assertExists()
        composeRule.onNodeWithText("OpenAI").assertExists()
        composeRule.onNodeWithText("Anthropic").assertExists()
        composeRule.onNodeWithText("gpt-4.1").assertExists()
        composeRule.onAllNodesWithText("Account availability: not checked")[0].assertExists()
    }

    @Test
    fun selectingModelReturnsItsIdForMatchingProvider() {
        var selectedModel: String? = null
        composeRule.setContent {
            MyApplicationTheme {
                ModelCatalogScreen(
                    selectedProvider = "OpenAI",
                    selectedModel = null,
                    onBack = {},
                    onSelectModel = { selectedModel = it }
                )
            }
        }

        composeRule.onAllNodesWithText("Use this model").onFirst().performClick()
        composeRule.runOnIdle { assertEquals("gpt-4.1", selectedModel) }
    }
}
