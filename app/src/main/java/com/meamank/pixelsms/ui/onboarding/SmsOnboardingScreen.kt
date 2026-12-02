package com.meamank.pixelsms.ui.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R

@Composable
internal fun SmsOnboardingScreen(
    state: SmsOnboardingState,
    onPrimaryClick: () -> Unit,
    onSkipNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when (state.step) {
        SmsSetupStep.DEFAULT_APP -> R.string.setup_default_title
        SmsSetupStep.MESSAGE_ACCESS -> R.string.setup_access_title
        SmsSetupStep.NOTIFICATIONS -> R.string.setup_notifications_title
        else -> R.string.setup_unavailable_title
    }
    val description = when (state.step) {
        SmsSetupStep.DEFAULT_APP -> R.string.setup_default_description
        SmsSetupStep.MESSAGE_ACCESS -> when {
            state.needsSettings -> R.string.setup_access_settings_description
            state.showRationale -> R.string.setup_access_rationale
            else -> R.string.setup_access_description
        }
        SmsSetupStep.NOTIFICATIONS -> R.string.setup_notifications_description
        else -> R.string.setup_unavailable_description
    }
    val action = when {
        state.step == SmsSetupStep.UNAVAILABLE -> R.string.setup_check_again
        state.needsSettings -> R.string.setup_open_settings
        state.step == SmsSetupStep.DEFAULT_APP -> R.string.setup_choose_default
        state.step == SmsSetupStep.MESSAGE_ACCESS -> R.string.setup_allow_access
        else -> R.string.setup_allow_notifications
    }
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(painterResource(R.drawable.chat_filled), contentDescription = null,
                        modifier = Modifier.padding(20.dp).size(32.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                if (state.step != SmsSetupStep.UNAVAILABLE) {
                    val number = when (state.step) {
                        SmsSetupStep.DEFAULT_APP -> 1
                        SmsSetupStep.MESSAGE_ACCESS -> 2
                        else -> 3
                    }
                    Text(stringResource(R.string.setup_step, number), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(title), style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() })
                Text(stringResource(description), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.roleDeclined && state.step == SmsSetupStep.DEFAULT_APP) {
                    Text(stringResource(R.string.setup_default_declined), style = MaterialTheme.typography.bodyMedium)
                }
                state.errorRes?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPrimaryClick, enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(if (state.busy) R.string.setup_waiting else action))
                    }
                    if (state.step == SmsSetupStep.NOTIFICATIONS) {
                        TextButton(onClick = onSkipNotifications, enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.setup_not_now))
                        }
                    }
                }
            }
        }
    }
}
