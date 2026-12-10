package com.example.ui.screens

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.AgentOrbitalState
import com.example.data.MicroAgentService
import com.example.data.PersonaAccentStyle
import com.example.data.PersonaCatalog
import com.example.data.WelcomePreviewTurn
import com.example.data.formatFriendlyAiError
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.onGoogleSignInClicked
import com.example.ui.components.IsoOrbitalAgentCore
import com.example.ui.components.ResonanceMessageView
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val AUTH_TAG = "AuthLandingScreen"

private val WELCOME_DEMO_PROMPTS = listOf(
    "Introduce yourself",
    "Demo-normalize a theory",
    "How does isomorphic sync work?"
)

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val previewAgent = remember { MicroAgentService() }
    val semantic = LocalIsoSyncColors.current

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(true) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Stateless pre-sign-in Welcome Micro Agent preview state (zero Firestore access before login)
    var selectedPersona by remember { mutableStateOf(PersonaCatalog.luminaProfile) }
    var previewInput by remember { mutableStateOf("") }
    var previewOrbitalState by remember { mutableStateOf(AgentOrbitalState.IDLE) }
    var previewTurns by remember { mutableStateOf<List<WelcomePreviewTurn>>(emptyList()) }
    var streamingPreviewText by remember { mutableStateOf("") }
    var previewError by remember { mutableStateOf<String?>(null) }
    var lastPreviewPrompt by remember { mutableStateOf<String?>(null) }

    val personaAccent = when (selectedPersona.parsedAccent()) {
        PersonaAccentStyle.CYAN -> MaterialTheme.colorScheme.primary
        PersonaAccentStyle.INDIGO -> semantic.theoryIndigo
        PersonaAccentStyle.EMERALD -> semantic.conceptEmerald
    }

    val isPreviewBusy = previewOrbitalState == AgentOrbitalState.THINKING ||
        previewOrbitalState == AgentOrbitalState.STREAMING

    fun translatePreviewTurn(sourceText: String) {
        if (isPreviewBusy) return
        previewError = null
        streamingPreviewText = ""
        previewOrbitalState = AgentOrbitalState.THINKING

        scope.launch {
            try {
                val translated = previewAgent.streamTranslateReply(
                    sourceText = sourceText,
                    onPartial = { partial ->
                        previewOrbitalState = AgentOrbitalState.STREAMING
                        streamingPreviewText = partial
                    }
                )
                if (translated.isBlank()) {
                    previewOrbitalState = AgentOrbitalState.ERROR
                    previewError = "Translate returned empty output. Retry below."
                    streamingPreviewText = ""
                } else {
                    previewTurns = (previewTurns + WelcomePreviewTurn(
                        isUser = false,
                        text = translated,
                        personaName = "Translate · ${selectedPersona.name}"
                    )).takeLast(6)
                    streamingPreviewText = ""
                    previewOrbitalState = AgentOrbitalState.SUCCESS
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_TAG, "Welcome translate failed", e)
                previewOrbitalState = AgentOrbitalState.ERROR
                streamingPreviewText = ""
                previewError = formatFriendlyAiError(e, "Translate preview failed.")
            }
        }
    }

    fun submitWelcomePrompt(rawPrompt: String) {
        val clean = rawPrompt.trim()
        if (clean.isEmpty() || isPreviewBusy) return

        val stripped = clean.lowercase().trimEnd('.', '!', '?', ' ')
        if (stripped == "translate" || stripped == "translate that") {
            val lastAgentTurn = previewTurns.lastOrNull { !it.isUser }
            if (lastAgentTurn != null) {
                previewInput = ""
                translatePreviewTurn(lastAgentTurn.text)
                return
            }
        }

        val promptForApi = when (clean) {
            "Introduce yourself" ->
                "Introduce yourself briefly in your active persona voice and tell Zane how you can help coordinate his cross-AI knowledge vault."
            "Demo-normalize a theory" ->
                "Demo-normalize this raw cross-AI note into IsoSync's canonical format: " +
                    "'Isomorphic Knowledge Bridge: mapping ChatGPT architecture specs and Claude theory proofs " +
                    "into a single bijective JSON/Markdown graph that stays consistent across Galaxy phone and tablet.'"
            else -> clean
        }

        lastPreviewPrompt = clean
        previewInput = ""
        previewError = null
        streamingPreviewText = ""
        previewOrbitalState = AgentOrbitalState.THINKING
        val historyBefore = previewTurns
        previewTurns = (previewTurns + WelcomePreviewTurn(isUser = true, text = clean)).takeLast(6)

        scope.launch {
            try {
                val reply = previewAgent.streamWelcomePreviewReply(
                    prompt = promptForApi,
                    persona = selectedPersona,
                    history = historyBefore,
                    onPartial = { partial ->
                        previewOrbitalState = AgentOrbitalState.STREAMING
                        streamingPreviewText = partial
                    }
                )
                if (reply.isBlank()) {
                    previewOrbitalState = AgentOrbitalState.ERROR
                    previewError = "Micro agent returned an empty preview. Try again."
                    streamingPreviewText = ""
                } else {
                    previewTurns = (previewTurns + WelcomePreviewTurn(
                        isUser = false,
                        text = reply,
                        personaName = selectedPersona.name
                    )).takeLast(6)
                    streamingPreviewText = ""
                    previewOrbitalState = AgentOrbitalState.SUCCESS
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_TAG, "Welcome preview failed", e)
                previewOrbitalState = AgentOrbitalState.ERROR
                streamingPreviewText = ""
                previewError = formatFriendlyAiError(e, "Unable to reach micro agent preview.")
            }
        }
    }

    LaunchedEffect(Unit) {
        autoSignInJob = attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            },
            scope = scope
        )
    }

    val radialBackdrop = Brush.radialGradient(
        colors = listOf(
            personaAccent.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.background
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .background(radialBackdrop)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Brand Header + Value Headline (immediately visible above the fold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_isosync_icon_1795946283242),
                    contentDescription = stringResource(R.string.cd_app_emblem),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ISOMORPHIC KNOWLEDGE & LUMINA ENGINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = personaAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.auth_headline),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 2. Primary Google Sign-In CTA — ALWAYS above the fold & immediately tappable
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        autoSignInJob?.cancel()
                        autoSignInJob = null
                        isCheckingSession = false
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.action_sign_in_google),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isCheckingSession && !isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Checking saved Google session…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. Interactive Pre-Sign-In Orbital Micro Agent Preview Card with Live Persona Switcher
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, personaAccent.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("welcome_micro_agent_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IsoOrbitalAgentCore(
                            state = previewOrbitalState,
                            coreSize = 52.dp,
                            accentStyle = selectedPersona.parsedAccent()
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = selectedPersona.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = personaAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "LIVE PREVIEW",
                                        style = MonoBadgeStyle,
                                        color = personaAccent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = when (previewOrbitalState) {
                                    AgentOrbitalState.THINKING -> "${selectedPersona.name} synthesizing preview…"
                                    AgentOrbitalState.STREAMING -> "Streaming live response…"
                                    AgentOrbitalState.SUCCESS -> "Preview ready · Sign in to sync your vault"
                                    AgentOrbitalState.ERROR -> "Preview paused · Tap retry below"
                                    else -> selectedPersona.tagline
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Live Welcome Persona Switcher — clears previous persona preview turns to prevent tone bleed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PersonaCatalog.builtInPersonas.forEach { persona ->
                            FilterChip(
                                selected = selectedPersona.id == persona.id,
                                onClick = {
                                    if (!isPreviewBusy && selectedPersona.id != persona.id) {
                                        selectedPersona = persona
                                        previewTurns = emptyList()
                                        streamingPreviewText = ""
                                        previewError = null
                                        previewOrbitalState = AgentOrbitalState.IDLE
                                    }
                                },
                                label = { Text(persona.name, maxLines = 1) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier.testTag("welcome_persona_${persona.id}")
                            )
                        }
                    }

                    // Quick demo chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WELCOME_DEMO_PROMPTS.forEachIndexed { index, prompt ->
                            AssistChip(
                                onClick = { submitWelcomePrompt(prompt) },
                                enabled = !isPreviewBusy,
                                label = { Text(prompt, maxLines = 1) },
                                modifier = Modifier.testTag("welcome_demo_chip_$index")
                            )
                        }
                    }

                    // Conversation preview transcript (session-only)
                    AnimatedVisibility(
                        visible = previewTurns.isNotEmpty() || streamingPreviewText.isNotEmpty() || previewOrbitalState == AgentOrbitalState.THINKING,
                        enter = fadeIn()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                previewTurns.takeLast(4).forEachIndexed { idx, turn ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (turn.isUser) "YOU" else turn.personaName.ifBlank { selectedPersona.name }.uppercase(),
                                                style = MonoBadgeStyle,
                                                color = if (turn.isUser) semantic.theoryIndigo else personaAccent
                                            )
                                            if (!turn.isUser && !turn.personaName.startsWith("Translate")) {
                                                TextButton(
                                                    onClick = { translatePreviewTurn(turn.text) },
                                                    enabled = !isPreviewBusy,
                                                    modifier = Modifier.testTag("welcome_translate_$idx")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Translate,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Translate", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        if (turn.isUser) {
                                            Text(
                                                text = turn.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        } else {
                                            ResonanceMessageView(
                                                text = turn.text,
                                                bodyStyle = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }

                                if (streamingPreviewText.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "${selectedPersona.name.uppercase()} · STREAMING",
                                            style = MonoBadgeStyle,
                                            color = personaAccent
                                        )
                                        ResonanceMessageView(
                                            text = streamingPreviewText,
                                            bodyStyle = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                } else if (previewOrbitalState == AgentOrbitalState.THINKING) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "${selectedPersona.name} thinking…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (previewError != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = previewError!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            lastPreviewPrompt?.let { retryPrompt ->
                                TextButton(onClick = { submitWelcomePrompt(retryPrompt) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    // Inline Welcome Micro Agent prompt field
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = previewInput,
                            onValueChange = { previewInput = it.take(500) },
                            placeholder = { Text("Speak with ${selectedPersona.name} or type \"Translate\"…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { submitWelcomePrompt(previewInput) }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("welcome_agent_input")
                        )
                        IconButton(
                            onClick = { submitWelcomePrompt(previewInput) },
                            enabled = previewInput.isNotBlank() && !isPreviewBusy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("welcome_agent_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_agent_prompt),
                                tint = personaAccent
                            )
                        }
                    }
                }
            }

            // 4. Compact capability highlights
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AuthFeatureRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Lumina, Luminexus v2.0 & Custom Identity Profiles",
                    subtitle = "Switch live personas, render Resonance → Action callouts, 1-tap Translate, and import Drive profiles."
                )
                AuthFeatureRow(
                    icon = Icons.Filled.CloudSync,
                    title = "Autonomous Sync & Multi-Device Consistency",
                    subtitle = "Watched folder delta sweeps every 30 min + cloud-synced agent threads across Galaxy phones & tablets."
                )
                AuthFeatureRow(
                    icon = Icons.Filled.Hub,
                    title = "Private Zero-Trust Vault & Cross-Platform Compare",
                    subtitle = "Per-user Firestore isolation, 1-tap Undo Activity Inbox, Share Sheet routing, and AI record comparison."
                )
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
