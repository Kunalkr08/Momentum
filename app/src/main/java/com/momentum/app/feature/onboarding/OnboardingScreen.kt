package com.momentum.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.momentum.app.feature.profile.PreferencesViewModel

private val interestOptions = listOf(
    "Career",
    "Fitness",
    "Nutrition",
    "Learning",
    "Projects",
    "Wellbeing",
)

@Composable
fun OnboardingScreen(viewModel: PreferencesViewModel) {
    val state by viewModel.state.collectAsState()
    var name by remember { mutableStateOf(state.preferences.displayName) }
    var selectedAreas by remember { mutableStateOf(state.preferences.interestAreas) }
    var nameError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("A little better, every day.", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Make space for the routines that move you forward.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; nameError = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What should we call you?") },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { message -> { Text(message) } },
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("What would you like to focus on?", style = MaterialTheme.typography.titleLarge)
            Text(
                "Choose any that feel right. You can change these later.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            interestOptions.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { interest ->
                        FilterChip(
                            selected = interest in selectedAreas,
                            onClick = {
                                selectedAreas = if (interest in selectedAreas) {
                                    selectedAreas - interest
                                } else {
                                    selectedAreas + interest
                                }
                            },
                            label = { Text(interest) },
                        )
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                if (name.isBlank()) {
                    nameError = "Enter your name to continue."
                } else {
                    viewModel.completeOnboarding(name, selectedAreas)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally),
            enabled = !state.isLoading,
        ) {
            Text("Get started")
        }
    }
}
