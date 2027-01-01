/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.constants.AiProviderKey
import com.jay.glossy.constants.AiSystemPromptKey
import com.jay.glossy.constants.DEFAULT_AI_SYSTEM_PROMPT
import com.jay.glossy.constants.DeeplApiKey
import com.jay.glossy.constants.DeeplFormalityKey
import com.jay.glossy.constants.LanguageCodeToName
import com.jay.glossy.constants.OpenRouterApiKey
import com.jay.glossy.constants.OpenRouterBaseUrlKey
import com.jay.glossy.constants.OpenRouterModelKey
import com.jay.glossy.constants.TranslateLanguageKey
import com.jay.glossy.constants.TranslateModeKey
import com.jay.glossy.shared.lyrics.AiModelCatalog
import com.jay.glossy.shared.lyrics.AiModelInfo
import com.jay.glossy.shared.lyrics.AiProviderPresets
import com.jay.glossy.shared.lyrics.LyricsTranslationClient
import com.jay.glossy.shared.lyrics.OpenRouterAuth
import com.jay.glossy.shared.lyrics.LyricsTranslationException
import com.jay.glossy.shared.ui.components.lyrics.toUserMessage
import com.jay.glossy.ui.component.EnumDialog
import com.jay.glossy.ui.component.Material3SettingsGroup
import com.jay.glossy.ui.component.Material3SettingsItem
import com.jay.glossy.ui.component.TextFieldDialog
import com.jay.glossy.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettings(navController: NavController) {
    var aiProvider by rememberPreference(AiProviderKey, "OpenRouter")
    var openRouterApiKey by rememberPreference(OpenRouterApiKey, "")
    var openRouterBaseUrl by rememberPreference(OpenRouterBaseUrlKey, "https://openrouter.ai/api/v1/chat/completions")
    var openRouterModel by rememberPreference(OpenRouterModelKey, AiProviderPresets.defaultLyricsModel)
    var translateLanguage by rememberPreference(TranslateLanguageKey, "en")
    var translateMode by rememberPreference(TranslateModeKey, "Literal")
    var deeplApiKey by rememberPreference(DeeplApiKey, "")
    var deeplFormality by rememberPreference(DeeplFormalityKey, "default")
    var aiSystemPrompt by rememberPreference(AiSystemPromptKey, "")

    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val modelCatalog = remember { AiModelCatalog() }
    val openRouterAuth = remember { OpenRouterAuth() }
    val translationClient = remember { LyricsTranslationClient() }

    DisposableEffect(openRouterAuth) {
        onDispose { openRouterAuth.cancel() }
    }

    val activePreset =
        remember(aiProvider) {
            AiProviderPresets.find(aiProvider)
                ?: AiProviderPresets.all.firstOrNull { it.id.equals(aiProvider, ignoreCase = true) }
        }
    val providerIds = remember { AiProviderPresets.all.map { it.id } }
    val isDeepL = aiProvider.equals("DeepL", ignoreCase = true)
    val isServiceProvider = activePreset != null && !activePreset.isAi
    val isEditableEndpoint = activePreset?.editableEndpoint == true || aiProvider == "Custom"
    val supportsOAuth = activePreset?.supportsOAuth == true
    val isKeyless = activePreset?.keyless == true

    val providerHelpText =
        mapOf(
            "OpenRouter" to stringResource(R.string.ai_provider_openrouter_help),
            "OpenAI" to stringResource(R.string.ai_provider_openai_help),
            "Perplexity" to stringResource(R.string.ai_provider_perplexity_help),
            "Claude" to stringResource(R.string.ai_provider_claude_help),
            "Gemini" to stringResource(R.string.ai_provider_gemini_help),
            "xAI" to stringResource(R.string.ai_provider_xai_help),
            "XAi" to stringResource(R.string.ai_provider_xai_help),
            "Mistral" to stringResource(R.string.ai_provider_mistral_help),
            "DeepL" to stringResource(R.string.ai_provider_deepl_help),
            "DeepL (keyless)" to "Free built-in DeepL endpoint — no API key required.",
            "Google Translate" to "Free Google Translate lyrics translation — no API key required.",
        )

    var showProviderDialog by rememberSaveable { mutableStateOf(false) }
    var showProviderHelpDialog by rememberSaveable { mutableStateOf(false) }
    var showTranslateModeDialog by rememberSaveable { mutableStateOf(false) }
    var showTranslateModeHelpDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showApiKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showDeeplApiKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showDeeplFormalityDialog by rememberSaveable { mutableStateOf(false) }
    var showBaseUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showModelDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomModelInput by rememberSaveable { mutableStateOf(false) }
    var showSystemPromptDialog by rememberSaveable { mutableStateOf(false) }

    // OpenRouter PKCE OAuth state
    var showOpenRouterCodeDialog by rememberSaveable { mutableStateOf(false) }
    var openRouterCodeInput by rememberSaveable { mutableStateOf("") }
    var openRouterAuthBusy by remember { mutableStateOf(false) }
    var openRouterAuthError by remember { mutableStateOf<String?>(null) }

    // Live AiModelCatalog state
    var catalogModels by remember { mutableStateOf<List<AiModelInfo>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var catalogRefreshNonce by remember { mutableIntStateOf(0) }
    var modelSearchQuery by rememberSaveable { mutableStateOf("") }
    var freeOnlyModels by rememberSaveable { mutableStateOf(false) }

    // Live connection probe state
    var testingConnection by remember { mutableStateOf(false) }
    var connectionTestMessage by remember { mutableStateOf<String?>(null) }
    var connectionTestSuccess by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(showModelDialog, activePreset?.id, openRouterApiKey, openRouterBaseUrl, catalogRefreshNonce) {
        if (!showModelDialog) return@LaunchedEffect
        val preset = activePreset ?: return@LaunchedEffect
        catalogModels = preset.curatedModels.map { it.info }.distinctBy { it.id }
        catalogError = null
        catalogLoading = true
        val res =
            withContext(Dispatchers.IO) {
                modelCatalog.models(
                    preset = preset,
                    apiKey = openRouterApiKey,
                    baseUrl = openRouterBaseUrl,
                    refresh = catalogRefreshNonce > 0,
                )
            }
        catalogLoading = false
        res
            .onSuccess { list ->
                if (list.isNotEmpty()) catalogModels = list.distinctBy { it.id }
            }.onFailure { err ->
                if (catalogModels.isEmpty()) {
                    catalogError = err.message ?: "Failed to load models"
                }
            }
    }

    if (showProviderHelpDialog) {
        AlertDialog(
            onDismissRequest = { showProviderHelpDialog = false },
            confirmButton = {
                TextButton(onClick = { showProviderHelpDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            icon = { Icon(painterResource(R.drawable.info), null) },
            title = { Text(stringResource(R.string.ai_provider_help)) },
            text = {
                val helpText =
                    providerHelpText[aiProvider]
                        ?: activePreset?.endpoint?.takeIf { it.isNotBlank() }?.let { "Endpoint: $it" }
                        ?: "Configure your AI provider API key and model to translate lyrics."
                val linkColor = MaterialTheme.colorScheme.primary
                val urlRegex = Regex("https?://[^\\s)]+")
                val annotated =
                    buildAnnotatedString {
                        append(helpText)
                        urlRegex.findAll(helpText).forEach { match ->
                            addLink(
                                LinkAnnotation.Url(
                                    url = match.value,
                                    styles =
                                        TextLinkStyles(
                                            style =
                                                SpanStyle(
                                                    color = linkColor,
                                                    textDecoration = TextDecoration.Underline,
                                                ),
                                        ),
                                ),
                                start = match.range.first,
                                end = match.range.last + 1,
                            )
                        }
                    }
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }

    if (showTranslateModeHelpDialog) {
        AlertDialog(
            onDismissRequest = { showTranslateModeHelpDialog = false },
            confirmButton = {
                TextButton(onClick = { showTranslateModeHelpDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            icon = { Icon(painterResource(R.drawable.info), null) },
            title = { Text(stringResource(R.string.ai_translation_mode)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.ai_translation_literal),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Translates the meaning of each lyric line into your target language.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.ai_translation_transcribed),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.ai_translation_transcribed_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
        )
    }

    if (showProviderDialog) {
        EnumDialog(
            onDismiss = { showProviderDialog = false },
            onSelect = { selected ->
                aiProvider = selected
                val preset = AiProviderPresets.find(selected)
                openRouterBaseUrl = preset?.endpoint.orEmpty()
                openRouterModel = preset?.defaultModel.orEmpty()
                connectionTestMessage = null
                connectionTestSuccess = null
                showProviderDialog = false
            },
            title = stringResource(R.string.ai_provider),
            current = activePreset?.id ?: aiProvider,
            values = providerIds,
            valueText = { it },
        )
    }

    if (showTranslateModeDialog) {
        EnumDialog(
            onDismiss = { showTranslateModeDialog = false },
            onSelect = {
                translateMode = it
                showTranslateModeDialog = false
            },
            title = stringResource(R.string.ai_translation_mode),
            current = translateMode,
            values = listOf("Literal", "Transcribed"),
            valueText = {
                when (it) {
                    "Literal" -> stringResource(R.string.ai_translation_literal)
                    "Transcribed" -> stringResource(R.string.ai_translation_transcribed)
                    else -> it
                }
            },
        )
    }

    if (showLanguageDialog) {
        EnumDialog(
            onDismiss = { showLanguageDialog = false },
            onSelect = {
                translateLanguage = it
                showLanguageDialog = false
            },
            title = stringResource(R.string.ai_target_language),
            current = translateLanguage,
            values = LanguageCodeToName.keys.toList(),
            valueText = { LanguageCodeToName[it] ?: it },
        )
    }

    if (showApiKeyDialog) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_api_key)) },
            icon = { Icon(painterResource(R.drawable.key), null) },
            initialTextFieldValue = TextFieldValue(text = openRouterApiKey),
            isInputValid = { true },
            onDone = {
                openRouterApiKey = it.trim()
                connectionTestMessage = null
                connectionTestSuccess = null
                showApiKeyDialog = false
            },
            onDismiss = { showApiKeyDialog = false },
        )
    }

    if (showOpenRouterCodeDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!openRouterAuthBusy) {
                    openRouterAuth.cancel()
                    showOpenRouterCodeDialog = false
                }
            },
            icon = { Icon(painterResource(R.drawable.login), null) },
            title = { Text("Complete OpenRouter Sign-In") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Approve access in your browser, then paste the authorization code shown by OpenRouter below.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = openRouterCodeInput,
                        onValueChange = {
                            openRouterCodeInput = it
                            openRouterAuthError = null
                        },
                        label = { Text("Authorization code") },
                        singleLine = true,
                        enabled = !openRouterAuthBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (openRouterAuthError != null) {
                        Text(
                            text = openRouterAuthError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !openRouterAuthBusy && openRouterCodeInput.isNotBlank(),
                    onClick = {
                        openRouterAuthBusy = true
                        openRouterAuthError = null
                        scope.launch {
                            val result =
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        openRouterAuth.exchange(openRouterCodeInput.trim())
                                    }
                                }
                            openRouterAuthBusy = false
                            result
                                .onSuccess { key ->
                                    openRouterApiKey = key
                                    openRouterCodeInput = ""
                                    connectionTestMessage = "Connected with OpenRouter account"
                                    connectionTestSuccess = true
                                    showOpenRouterCodeDialog = false
                                }.onFailure { err ->
                                    openRouterAuthError = err.message ?: "Failed to exchange code"
                                }
                        }
                    },
                ) {
                    if (openRouterAuthBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Connect")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !openRouterAuthBusy,
                    onClick = {
                        openRouterAuth.cancel()
                        openRouterCodeInput = ""
                        openRouterAuthError = null
                        showOpenRouterCodeDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showDeeplApiKeyDialog) {
        TextFieldDialog(
            title = { Text("DeepL ${stringResource(R.string.ai_api_key)}") },
            icon = { Icon(painterResource(R.drawable.key), null) },
            initialTextFieldValue = TextFieldValue(text = deeplApiKey),
            isInputValid = { true },
            onDone = {
                deeplApiKey = it.trim()
                connectionTestMessage = null
                connectionTestSuccess = null
                showDeeplApiKeyDialog = false
            },
            onDismiss = { showDeeplApiKeyDialog = false },
        )
    }

    if (showDeeplFormalityDialog) {
        EnumDialog(
            onDismiss = { showDeeplFormalityDialog = false },
            onSelect = {
                deeplFormality = it
                showDeeplFormalityDialog = false
            },
            title = stringResource(R.string.ai_deepl_formality),
            current = deeplFormality,
            values = listOf("default", "more", "less"),
            valueText = {
                when (it) {
                    "default" -> stringResource(R.string.ai_deepl_formality_default)
                    "more" -> stringResource(R.string.ai_deepl_formality_more)
                    "less" -> stringResource(R.string.ai_deepl_formality_less)
                    else -> it
                }
            },
        )
    }

    if (showBaseUrlDialog && isEditableEndpoint) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_base_url)) },
            icon = { Icon(painterResource(R.drawable.link), null) },
            initialTextFieldValue = TextFieldValue(text = openRouterBaseUrl),
            onDone = {
                openRouterBaseUrl = it.trim()
                connectionTestMessage = null
                connectionTestSuccess = null
                showBaseUrlDialog = false
            },
            onDismiss = { showBaseUrlDialog = false },
        )
    }

    if (showModelDialog) {
        val hasFreeModels = remember(catalogModels) { catalogModels.any { it.free } }
        val filteredModels =
            remember(catalogModels, modelSearchQuery, freeOnlyModels) {
                val q = modelSearchQuery.trim()
                catalogModels.filter { model ->
                    (!freeOnlyModels || model.free) &&
                        (
                            q.isEmpty() ||
                                model.id.contains(q, ignoreCase = true) ||
                                model.name.contains(q, ignoreCase = true)
                        )
                }
            }

        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.ai_model))
                    IconButton(
                        enabled = !catalogLoading,
                        onClick = { catalogRefreshNonce++ },
                    ) {
                        if (catalogLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(painterResource(R.drawable.refresh), contentDescription = "Refresh models")
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = modelSearchQuery,
                        onValueChange = { modelSearchQuery = it },
                        placeholder = { Text("Search models") },
                        leadingIcon = { Icon(painterResource(R.drawable.search), contentDescription = null) },
                        trailingIcon =
                            if (modelSearchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { modelSearchQuery = "" }) {
                                        Icon(painterResource(R.drawable.close), contentDescription = null)
                                    }
                                }
                            } else {
                                null
                            },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (hasFreeModels) {
                        FilterChip(
                            selected = freeOnlyModels,
                            onClick = { freeOnlyModels = !freeOnlyModels },
                            label = { Text("Free only") },
                        )
                    }

                    if (catalogError != null) {
                        Text(
                            text = catalogError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    if (filteredModels.isEmpty() && !catalogLoading) {
                        Text(
                            text = "No matching models. Use Custom to enter any model ID.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp),
                        ) {
                            items(filteredModels, key = { it.id }) { model ->
                                val selected = model.id == openRouterModel
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                openRouterModel = model.id
                                                connectionTestMessage = null
                                                connectionTestSuccess = null
                                                showModelDialog = false
                                            }.padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = model.name.ifBlank { model.id },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color =
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (model.name.isNotBlank() && model.name != model.id) {
                                            Text(
                                                text = model.id,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val priceBadge = formatModelPricing(model)
                                        if (priceBadge != null) {
                                            Text(
                                                text = priceBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color =
                                                    if (model.free) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            painter = painterResource(R.drawable.check),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showModelDialog = false
                        showCustomModelInput = true
                    },
                ) {
                    Text("Custom…")
                }
            },
            dismissButton = {
                TextButton(onClick = { showModelDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showCustomModelInput) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_model)) },
            icon = { Icon(painterResource(R.drawable.discover_tune), null) },
            initialTextFieldValue = TextFieldValue(text = openRouterModel),
            onDone = {
                openRouterModel = it.trim()
                connectionTestMessage = null
                connectionTestSuccess = null
                showCustomModelInput = false
            },
            onDismiss = { showCustomModelInput = false },
        )
    }

    if (showSystemPromptDialog) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_system_prompt)) },
            icon = { Icon(painterResource(R.drawable.edit), null) },
            initialTextFieldValue = TextFieldValue(text = aiSystemPrompt.ifBlank { DEFAULT_AI_SYSTEM_PROMPT }),
            singleLine = false,
            maxLines = 12,
            isInputValid = { true },
            onDone = {
                aiSystemPrompt = if (it.isBlank() || it == DEFAULT_AI_SYSTEM_PROMPT) "" else it
                showSystemPromptDialog = false
            },
            onDismiss = { showSystemPromptDialog = false },
            extraContent = {
                if (aiSystemPrompt.isNotBlank()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                aiSystemPrompt = ""
                                showSystemPromptDialog = false
                            },
                        ) {
                            Text(stringResource(R.string.ai_system_prompt_reset))
                        }
                    }
                }
            },
        )
    }

    Column(
        Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            ).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top,
                ),
            ),
        )

        Material3SettingsGroup(
            title = stringResource(R.string.ai_provider),
            items =
                buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.explore_outlined),
                            title = { Text(stringResource(R.string.ai_provider)) },
                            description = { Text(activePreset?.id ?: aiProvider) },
                            onClick = { showProviderDialog = true },
                            trailingContent = {
                                IconButton(onClick = { showProviderHelpDialog = true }) {
                                    Icon(
                                        painterResource(R.drawable.info),
                                        contentDescription = stringResource(R.string.ai_provider_help),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                        ),
                    )
                    if (isEditableEndpoint) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.link),
                                title = { Text(stringResource(R.string.ai_base_url)) },
                                description = { Text(openRouterBaseUrl.ifBlank { stringResource(R.string.not_set) }) },
                                onClick = { showBaseUrlDialog = true },
                            ),
                        )
                    }
                },
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.ai_setup_guide),
            items =
                buildList {
                    if (isDeepL) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.key),
                                title = { Text("DeepL ${stringResource(R.string.ai_api_key)}") },
                                description = {
                                    Text(
                                        if (deeplApiKey.isNotEmpty()) {
                                            "•".repeat(minOf(deeplApiKey.length, 8))
                                        } else {
                                            stringResource(R.string.not_set)
                                        },
                                    )
                                },
                                onClick = { showDeeplApiKeyDialog = true },
                            ),
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text(stringResource(R.string.ai_deepl_formality)) },
                                description = {
                                    Text(
                                        when (deeplFormality) {
                                            "default" -> stringResource(R.string.ai_deepl_formality_default)
                                            "more" -> stringResource(R.string.ai_deepl_formality_more)
                                            "less" -> stringResource(R.string.ai_deepl_formality_less)
                                            else -> deeplFormality
                                        },
                                    )
                                },
                                onClick = { showDeeplFormalityDialog = true },
                            ),
                        )
                    } else if (!isServiceProvider) {
                        if (supportsOAuth) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(if (openRouterApiKey.isNotBlank()) R.drawable.logout else R.drawable.login),
                                    title = {
                                        Text(
                                            if (openRouterApiKey.isNotBlank()) {
                                                "Reconnect OpenRouter account"
                                            } else {
                                                "Sign in with OpenRouter"
                                            },
                                        )
                                    },
                                    description = {
                                        Text(
                                            if (openRouterApiKey.isNotBlank()) {
                                                "API key connected — tap to re-authorize via PKCE"
                                            } else {
                                                "One-tap PKCE sign-in to generate an API key automatically"
                                            },
                                        )
                                    },
                                    onClick = {
                                        openRouterAuthError = null
                                        openRouterCodeInput = ""
                                        val authUrl = openRouterAuth.start()
                                        runCatching { uriHandler.openUri(authUrl) }
                                            .onSuccess { showOpenRouterCodeDialog = true }
                                            .onFailure {
                                                openRouterAuth.cancel()
                                                connectionTestSuccess = false
                                                connectionTestMessage = "Could not open browser for OpenRouter sign-in"
                                            }
                                    },
                                ),
                            )
                        }
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.key),
                                title = { Text(stringResource(R.string.ai_api_key)) },
                                description = {
                                    Text(
                                        when {
                                            openRouterApiKey.isNotEmpty() -> "•".repeat(minOf(openRouterApiKey.length, 8))
                                            isKeyless -> "Optional for free models"
                                            else -> stringResource(R.string.not_set)
                                        },
                                    )
                                },
                                onClick = { showApiKeyDialog = true },
                            ),
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.discover_tune),
                                title = { Text(stringResource(R.string.ai_model)) },
                                description = { Text(openRouterModel.ifBlank { stringResource(R.string.not_set) }) },
                                onClick = {
                                    modelSearchQuery = ""
                                    showModelDialog = true
                                },
                            ),
                        )
                    }

                    add(
                        Material3SettingsItem(
                            icon =
                                painterResource(
                                    when (connectionTestSuccess) {
                                        true -> R.drawable.check
                                        false -> R.drawable.error
                                        null -> R.drawable.refresh
                                    },
                                ),
                            title = { Text("Test connection") },
                            description = {
                                Text(
                                    when {
                                        testingConnection -> "Testing provider and model…"
                                        connectionTestMessage != null -> connectionTestMessage!!
                                        else -> "Verify credentials and translate a sample line"
                                    },
                                    color =
                                        when (connectionTestSuccess) {
                                            true -> MaterialTheme.colorScheme.primary
                                            false -> MaterialTheme.colorScheme.error
                                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            },
                            trailingContent =
                                if (testingConnection) {
                                    {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                } else {
                                    null
                                },
                            onClick = {
                                if (testingConnection) return@Material3SettingsItem
                                testingConnection = true
                                connectionTestMessage = null
                                connectionTestSuccess = null
                                scope.launch {
                                    val res =
                                        withContext(Dispatchers.IO) {
                                            translationClient.probeLyricsAiConnection(
                                                provider = activePreset?.id ?: aiProvider,
                                                targetLanguage = translateLanguage,
                                                translationMode = translateMode,
                                                activationMode = "Manual",
                                                apiKey = openRouterApiKey,
                                                baseUrl = openRouterBaseUrl,
                                                translationModel = openRouterModel,
                                                systemPrompt = aiSystemPrompt,
                                                deepLApiKey = deeplApiKey,
                                                deepLFormality = deeplFormality,
                                            )
                                        }
                                    testingConnection = false
                                    res
                                        .onSuccess { probe ->
                                            connectionTestSuccess = true
                                            val sample = probe.translatedSample?.takeIf { it.isNotBlank() }
                                            connectionTestMessage =
                                                if (sample != null) {
                                                    "Connected — \"Hello\" → \"$sample\""
                                                } else {
                                                    "Connection verified"
                                                }
                                        }.onFailure { err ->
                                            connectionTestSuccess = false
                                            connectionTestMessage = if (err is LyricsTranslationException) err.failure.toUserMessage() else (err.message ?: "Connection test failed")
                                        }
                                }
                            },
                        ),
                    )
                },
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.ai_translation_mode),
            items =
                buildList {
                    if (!isDeepL && !aiProvider.equals("DeepL (keyless)", ignoreCase = true)) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.translate),
                                title = { Text(stringResource(R.string.ai_translation_mode)) },
                                description = {
                                    Text(
                                        when (translateMode) {
                                            "Literal" -> stringResource(R.string.ai_translation_literal)
                                            "Transcribed" -> stringResource(R.string.ai_translation_transcribed)
                                            else -> translateMode
                                        },
                                    )
                                },
                                onClick = { showTranslateModeDialog = true },
                                trailingContent = {
                                    IconButton(onClick = { showTranslateModeHelpDialog = true }) {
                                        Icon(
                                            painterResource(R.drawable.info),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                            ),
                        )
                    }
                    if (!isServiceProvider) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.edit),
                                title = { Text(stringResource(R.string.ai_system_prompt)) },
                                description = {
                                    Text(
                                        if (aiSystemPrompt.isNotBlank()) {
                                            aiSystemPrompt.take(60).let {
                                                if (aiSystemPrompt.length > 60) "$it…" else it
                                            }
                                        } else {
                                            stringResource(R.string.ai_system_prompt_default)
                                        },
                                    )
                                },
                                onClick = { showSystemPromptDialog = true },
                            ),
                        )
                    }
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.language),
                            title = { Text(stringResource(R.string.ai_target_language)) },
                            description = { Text(LanguageCodeToName[translateLanguage] ?: translateLanguage) },
                            onClick = { showLanguageDialog = true },
                        ),
                    )
                },
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.ai_lyrics_translation)) },
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

private fun formatModelPricing(model: AiModelInfo): String? {
    if (model.free) return "Free"
    val inp = model.inputUsdPerMTok
    val out = model.outputUsdPerMTok
    return when {
        inp != null && out != null -> String.format(Locale.US, "$%.2f / $%.2f per 1M tokens", inp, out)
        inp != null -> String.format(Locale.US, "$%.2f / 1M input", inp)
        else -> null
    }
}
