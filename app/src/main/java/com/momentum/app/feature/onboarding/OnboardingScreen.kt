package com.momentum.app.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumIcon
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.feature.account.AccountForm
import com.momentum.app.feature.account.AccountMode
import com.momentum.app.feature.account.AccountViewModel
import com.momentum.app.feature.profile.PreferencesViewModel

val interestOptions = listOf(
    "Career",
    "Fitness",
    "Learning",
    "Nutrition",
    "Projects",
    "Wellbeing",
)

private enum class OnboardingStep { WELCOME, ACCOUNT, FOCUS }

/** Welcome → sign up or sign in (optional) → name and focus areas → Today. */
@Composable
fun OnboardingScreen(
    viewModel: PreferencesViewModel,
    accountViewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val accountState by accountViewModel.state.collectAsState()
    var step by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }
    var name by rememberSaveable { mutableStateOf(state.preferences.displayName) }

    // Once signed in or registered, move on and reuse the account's name.
    LaunchedEffect(accountState.account) {
        val account = accountState.account
        if (account != null && step == OnboardingStep.ACCOUNT) {
            if (name.isBlank()) name = account.displayName
            step = OnboardingStep.FOCUS
        }
    }
    BackHandler(enabled = step != OnboardingStep.WELCOME) {
        step = if (step == OnboardingStep.FOCUS && accountState.account == null) OnboardingStep.ACCOUNT else OnboardingStep.WELCOME
    }

    when (step) {
        OnboardingStep.WELCOME -> WelcomeStep(
            onGetStarted = {
                accountViewModel.setMode(AccountMode.REGISTER)
                step = OnboardingStep.ACCOUNT
            },
            onSignIn = {
                accountViewModel.setMode(AccountMode.SIGN_IN)
                step = OnboardingStep.ACCOUNT
            },
        )
        OnboardingStep.ACCOUNT -> Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            MomentumCircleButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = { step = OnboardingStep.WELCOME })
            AccountForm(
                state = accountState,
                viewModel = accountViewModel,
                onSkip = { step = OnboardingStep.FOCUS },
            )
        }
        OnboardingStep.FOCUS -> FocusStep(
            name = name,
            onNameChange = { name = it },
            initialAreas = state.preferences.interestAreas,
            error = state.error,
            enabled = !state.isLoading,
            onBack = { step = if (accountState.account == null) OnboardingStep.ACCOUNT else OnboardingStep.WELCOME },
            onContinue = { areas -> viewModel.completeOnboarding(name.trim(), areas) },
        )
    }
}

@Composable
private fun WelcomeStep(onGetStarted: () -> Unit, onSignIn: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {}
            PreviewCard()
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 24.dp),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, tint = Color(0xFFE07A2E), modifier = Modifier.size(18.dp))
                    Text("4-day streak", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("A little better,\nevery day.", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Make space for the routines that move you forward.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomentumPrimaryButton(text = "Get started", onClick = onGetStarted)
            TextButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("I already have an account", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** A small decorative preview of the Today list. */
@Composable
private fun PreviewCard() {
    Surface(
        modifier = Modifier.width(286.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            PreviewRow(Icons.Outlined.Code, Color(0xFF2F62A8), "DSA practice", "2 problems", done = true)
            PreviewRow(Icons.Outlined.FitnessCenter, Color(0xFFB4561C), "Gym", "45 min", done = true)
            PreviewRow(Icons.Outlined.Book, Color(0xFF5E4FA2), "Reading", "20 pages", done = false)
        }
    }
}

@Composable
private fun PreviewRow(icon: ImageVector, color: Color, title: String, subtitle: String, done: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MomentumIcon(icon = icon, color = color, size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = if (done) MaterialTheme.colorScheme.primary else Color.Transparent,
            border = if (done) null else BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            if (done) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun FocusStep(
    name: String,
    onNameChange: (String) -> Unit,
    initialAreas: Set<String>,
    error: String?,
    enabled: Boolean,
    onBack: () -> Unit,
    onContinue: (Set<String>) -> Unit,
) {
    var areas by rememberSaveable { mutableStateOf(initialAreas.toList()) }
    var nameError by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        MomentumCircleButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = onBack)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("What would you like to focus on?", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Choose any that feel right. You can change these later.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("What should we call you?", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = name,
                onValueChange = { onNameChange(it); nameError = null },
                placeholder = { Text("Your name") },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { message -> { Text(message) } },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            interestOptions.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { option ->
                        val selected = option in areas
                        FocusTile(
                            label = option,
                            icon = focusIcon(option),
                            selected = selected,
                            onClick = { areas = if (selected) areas - option else areas + option },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        MomentumPrimaryButton(
            text = "Continue",
            enabled = enabled,
            onClick = {
                if (name.isBlank()) nameError = "Enter your name to continue." else onContinue(areas.toSet())
            },
        )
    }
}

@Composable
private fun FocusTile(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(96.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun focusIcon(option: String): ImageVector = when (option) {
    "Career" -> Icons.Outlined.WorkOutline
    "Fitness" -> Icons.Outlined.FitnessCenter
    "Learning" -> Icons.Outlined.School
    "Nutrition" -> Icons.Outlined.Restaurant
    "Projects" -> Icons.Outlined.Code
    else -> Icons.Outlined.FavoriteBorder
}
