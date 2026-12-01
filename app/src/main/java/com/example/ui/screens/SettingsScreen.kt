package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ZaytharPreferences
import com.example.domain.ProviderRoute
import com.example.domain.SupportedLanguage
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberCardHeader
import com.example.ui.components.CyberSecondaryButton
import com.example.ui.components.CyberSectionTitle
import com.example.ui.components.TelemetryBar
import com.example.ui.components.ZaytharSpiralEmblem
import com.example.ui.theme.AccentSwatches
import com.example.ui.theme.LocalCyberColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: ZaytharPreferences,
    onUpdatePrefs: ((ZaytharPreferences) -> ZaytharPreferences) -> Unit,
    onSelectAccent: (Long) -> Unit,
    onToast: (String) -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val cyber = LocalCyberColors.current
    var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    var langExpanded by remember { mutableStateOf(false) }
    var modelExpanded by remember { mutableStateOf(false) }
    val currentLanguage = SupportedLanguage.fromCode(prefs.languageCode)
    val currentRoute = ProviderRoute.fromId(prefs.selectedProviderRoute)

    val showGeneral = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.GENERAL
    val showAppearance = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.APPEARANCE
    val showPersonalization = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.PERSONALIZATION
    val showVoice = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.VOICE
    val showSecurity = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.SECURITY
    val showAbout = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.ABOUT

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            CyberSectionTitle(
                eyebrow = "ZAYTHAR SETTINGS & APPEARANCE",
                titlePrefix = "Settings",
                titleAccent = "Center",
                trailing = {
                    Text(
                        text = "AUTO-SAVED",
                        style = MaterialTheme.typography.labelSmall,
                        color = cyber.accentSoft
                    )
                }
            )
        }

        item {
            SettingsCategoryPills(
                selected = selectedCategory,
                onSelect = { selectedCategory = it }
            )
        }

        if (showGeneral) {
            item {
                CyberCard(modifier = Modifier.fillMaxWidth()) {
                    CyberCardHeader(title = "GENERAL & COGNITIVE ENGINE", badge = currentRoute.title)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { langExpanded = true }
                                    .testTag("settings_language_dropdown"),
                                shape = MaterialTheme.shapes.small,
                                color = cyber.panelElevated,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("LANGUAGE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(currentLanguage.displayName, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            DropdownMenu(expanded = langExpanded, onDismissRequest = { langExpanded = false }) {
                                SupportedLanguage.entries.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang.displayName) },
                                        onClick = {
                                            onUpdatePrefs { it.copy(languageCode = lang.code) }
                                            langExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { modelExpanded = true }
                                    .testTag("settings_model_dropdown"),
                                shape = MaterialTheme.shapes.small,
                                color = cyber.panelElevated,
                                border = BorderStroke(1.dp, cyber.accent.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("DEFAULT MODEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(currentRoute.title, style = MaterialTheme.typography.bodyMedium, color = cyber.accentSoft)
                                }
                            }
                            DropdownMenu(expanded = modelExpanded, onDismissRequest = { modelExpanded = false }) {
                                ProviderRoute.entries.forEach { route ->
                                    DropdownMenuItem(
                                        text = { Text(route.title) },
                                        onClick = {
                                            onUpdatePrefs { it.copy(selectedProviderRoute = route.id) }
                                            modelExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    CyberToggleRow("Deep thinking mode (provider effort control)", prefs.thinkingEnabled, { c ->
                        onUpdatePrefs { it.copy(thinkingEnabled = c) }
                    }, testTag = "thinking_mode_settings_switch")
                    CyberToggleRow("Use secure companion backend for GPT / Claude / auto routing", prefs.useCompanionBackend, { c ->
                        onUpdatePrefs { it.copy(useCompanionBackend = c) }
                    }, testTag = "companion_backend_settings_switch")
                    OutlinedTextField(
                        value = prefs.companionBackendUrl,
                        onValueChange = { value ->
                            if (value.length <= 512) onUpdatePrefs { it.copy(companionBackendUrl = value.trim()) }
                        },
                        label = { Text("COMPANION BACKEND HTTPS URL") },
                        placeholder = { Text("https://your-backend.example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("companion_backend_url_input")
                    )
                    Text(
                        text = "OpenAI and Claude keys belong in the deployed server environment, never on this phone. Release builds require HTTPS; use localhost/10.0.2.2 only for debug testing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CyberToggleRow("Auto-mirror language (Urdu / Roman Urdu / Multi)", prefs.autoMirrorLanguage, { c ->
                        onUpdatePrefs { it.copy(autoMirrorLanguage = c) }
                    }, testTag = "auto_mirror_language_switch")
                    CyberToggleRow("Neural overdrive", prefs.neuralOverdrive, { c ->
                        onUpdatePrefs { it.copy(neuralOverdrive = c) }
                    })
                    CyberToggleRow("Auto cognition", prefs.autoCognition, { c ->
                        onUpdatePrefs { it.copy(autoCognition = c) }
                    })
                    CyberToggleRow("3D holographic motion effects", prefs.motion3dEnabled, { c ->
                        onUpdatePrefs { it.copy(motion3dEnabled = c) }
                    })

                    Spacer(modifier = Modifier.height(8.dp))
                    CyberSliderRow("Processing velocity", prefs.processingVelocity) { v ->
                        onUpdatePrefs { it.copy(processingVelocity = v) }
                    }
                    CyberSliderRow("Synaptic depth", prefs.synapticDepth) { v ->
                        onUpdatePrefs { it.copy(synapticDepth = v) }
                    }
                    CyberSliderRow("Response precision", prefs.responsePrecision) { v ->
                        onUpdatePrefs { it.copy(responsePrecision = v) }
                    }
                    CyberSliderRow("Creativity bias", prefs.creativityBias) { v ->
                        onUpdatePrefs { it.copy(creativityBias = v) }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    CyberSecondaryButton(
                        text = "RESET DEFAULTS",
                        onClick = {
                            onUpdatePrefs { ZaytharPreferences() }
                            onToast("Settings reset to defaults.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "reset_settings_button"
                    )
                }
            }
        }

        if (showAppearance) {
            item {
                CyberCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                    CyberCardHeader(title = "APPEARANCE & THEME", badge = prefs.themeMode.label.uppercase())

                    Text(
                        text = "CHOOSE HOW ZAYTHAR AI LOOKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ThemeVisualPreviewCards(
                        selectedMode = prefs.themeMode,
                        onSelectMode = { mode ->
                            onUpdatePrefs { it.copy(themeMode = mode) }
                            onToast("Chat theme set to ${mode.label}.")
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "COLOR THEME",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentSwatches.forEach { (hex, name) ->
                            CircularAccentSwatch(
                                color = Color(hex),
                                selected = prefs.accentHex == hex,
                                name = name,
                                onClick = { onSelectAccent(hex) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    CyberToggleRow("Holographic interface", prefs.holographicUi, { c ->
                        onUpdatePrefs { it.copy(holographicUi = c) }
                    })
                    CyberSliderRow("Secondary glow", prefs.glowStrength) { v ->
                        onUpdatePrefs { it.copy(glowStrength = v) }
                    }
                    CyberSliderRow("Metallic specularity", prefs.metalSpecularity) { v ->
                        onUpdatePrefs { it.copy(metalSpecularity = v) }
                    }
                    CyberSliderRow("Contrast", prefs.contrastStrength) { v ->
                        onUpdatePrefs { it.copy(contrastStrength = v) }
                    }
                    TelemetryBar("Interface glow", "${prefs.glowStrength.toInt()}%", prefs.glowStrength / 100f)
                }
            }
        }

        if (showPersonalization) {
            item {
                CyberCard(modifier = Modifier.fillMaxWidth()) {
                    CyberCardHeader(title = "PERSONALIZATION & EMPATHY", badge = prefs.personaStyle.uppercase())
                    Text(
                        text = "Empathy: ${prefs.empathyRatio.toInt()}% · Cognitive: ${prefs.cognitiveCapacity.toInt()}% · Adaptability: ${prefs.adaptability.toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CyberSecondaryButton(
                        text = "OPEN AI PERSONA BUILDER",
                        onClick = { onNavigate("persona") },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "settings_open_persona_button"
                    )
                }
            }
        }

        if (showVoice) {
            item {
                CyberCard(modifier = Modifier.fillMaxWidth()) {
                    CyberCardHeader(title = "VOICE & SPEECH", badge = "GEMINI 3.8 LIVE")
                    CyberToggleRow("Read chat replies aloud (TTS)", prefs.speakReplies, { c ->
                        onUpdatePrefs { it.copy(speakReplies = c) }
                    })
                    Spacer(modifier = Modifier.height(8.dp))
                    CyberSecondaryButton(
                        text = "OPEN LIVE VOICE & AUDIO NEXUS",
                        onClick = { onNavigate("voice_audio") },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "settings_open_voice_button"
                    )
                }
            }
        }

        if (showSecurity || showAbout) {
            item {
                CyberCard(modifier = Modifier.fillMaxWidth()) {
                    CyberCardHeader(title = "DATA, SECURITY & ABOUT", badge = "v2.0.0")
                    Text(
                        text = "Operator: ${prefs.operatorName} · Cloud Firestore UID-scoped storage + Firebase App Check.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CyberSecondaryButton(
                            text = "SECURITY",
                            onClick = { onNavigate("security") },
                            modifier = Modifier.weight(1f),
                            testTag = "settings_open_security_button"
                        )
                        CyberSecondaryButton(
                            text = "LIBRARY & RAG",
                            onClick = { onNavigate("library") },
                            modifier = Modifier.weight(1f),
                            testTag = "settings_open_library_button"
                        )
                    }
                }
            }
        }
    }
}
