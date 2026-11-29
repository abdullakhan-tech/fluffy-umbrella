package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderRouteTest {
    private val firebaseAiLogicSupportedModels = setOf(
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite"
    )

    @Test
    fun hybridUsesFlashAsPrimaryModel() {
        assertEquals("gemini-3.8-flash", ProviderRoute.HYBRID.modelName)
    }

    @Test
    fun singleModelRoutesUseTheirConfiguredModels() {
        assertEquals("gemini-3.8-flash", ProviderRoute.FLASH.modelName)
        assertEquals("gemini-3.5-flash-lite", ProviderRoute.LITE.modelName)
    }

    @Test
    fun unknownPreferenceSafelyDefaultsToHybrid() {
        assertEquals(ProviderRoute.HYBRID, ProviderRoute.fromId("unknown-provider"))
    }

    @Test
    fun supportedFirebaseRoutesUseAllowListedModels() {
        assertTrue(
            listOf(ProviderRoute.HYBRID, ProviderRoute.FLASH, ProviderRoute.LITE)
                .all { it.modelName in firebaseAiLogicSupportedModels }
        )
    }

    @Test
    fun pythonCompanionRouteHasExpectedAttributes() {
        assertEquals("companion-server", ProviderRoute.PYTHON_COMPANION.modelName)
        assertEquals("auto", ProviderRoute.PYTHON_COMPANION.companionProvider)
        assertEquals(ProviderRoute.PYTHON_COMPANION, ProviderRoute.fromId("python_companion"))
    }

    @Test
    fun openAiAstraRouteUsesVerifiedResponsesApiModel() {
        assertEquals("gpt-6.2-astra", ProviderRoute.OPENAI_ASTRA.modelName)
        assertEquals("openai", ProviderRoute.OPENAI_ASTRA.companionProvider)
        assertEquals(ProviderRoute.OPENAI_ASTRA, ProviderRoute.fromId("openai_astra"))
    }

    @Test
    fun claudeRoutesUseAnthropicProviderAndOfficialModelIds() {
        assertEquals("claude-opus-5-5", ProviderRoute.CLAUDE_OPUS.modelName)
        assertEquals("claude-sonnet-5-5", ProviderRoute.CLAUDE_SONNET.modelName)
        assertEquals("anthropic", ProviderRoute.CLAUDE_OPUS.companionProvider)
        assertEquals("anthropic", ProviderRoute.CLAUDE_SONNET.companionProvider)
    }

    @Test
    fun externalRoutesUseFirebaseGeminiForNativeWorkspaceFeatures() {
        val openAiModels = ZaytharSystemPrompts.candidateModelsForWorkspace(ProviderRoute.OPENAI_ASTRA.id)
        val claudeModels = ZaytharSystemPrompts.candidateModelsForWorkspace(ProviderRoute.CLAUDE_OPUS.id)

        assertTrue(openAiModels.first().startsWith("gemini-"))
        assertTrue(claudeModels.first().startsWith("gemini-"))
    }

    @Test
    fun everyRouteHasAnIdAndModelName() {
        assertTrue(ProviderRoute.entries.all { it.id.isNotBlank() && it.modelName.isNotBlank() })
        assertFalse(ProviderRoute.entries.map { it.id }.toSet().size < ProviderRoute.entries.size)
    }
}
