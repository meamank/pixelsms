package com.meamank.pixelsms.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R

/**
 * The app's one snackbar host: a standard Material snackbar with safe
 * horizontal margins, a solid inverse-surface background, and swipe-to-dismiss
 * in either direction.
 *
 * Taps on the action still go through [SnackbarData.performAction]; a SWIPE is
 * always a plain dismissal, never the action, so swiping an UNDO snackbar
 * means "keep the delete". Deletion timing does not depend on this at all -
 * the staged provider commit runs on the undo manager's own schedule.
 *
 * The swipe state is keyed on the snackbar's data so each new snackbar starts
 * at rest; a shared state would arrive already dismissed after the first
 * swipe and the next snackbar would never be visible.
 */
@Composable
fun SwipeDismissSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        key(data) {
            val swipeState = rememberSwipeToDismissBoxState()
            LaunchedEffect(swipeState.currentValue) {
                if (swipeState.currentValue != SwipeToDismissBoxValue.Settled) {
                    data.dismiss()
                }
            }
            val contentColor = MaterialTheme.colorScheme.inverseOnSurface
            val actionColor = MaterialTheme.colorScheme.inversePrimary
            SwipeToDismissBox(
                state = swipeState,
                // Nothing is revealed behind a snackbar: it simply slides off.
                backgroundContent = { Box(modifier = Modifier) },
                content = {
                    Snackbar(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = contentColor,
                        action =
                            data.visuals.actionLabel?.let { label ->
                                {
                                    TextButton(onClick = { data.performAction() }) {
                                        Text(text = label, color = actionColor)
                                    }
                                }
                            },
                        dismissAction =
                            if (data.visuals.withDismissAction) {
                                {
                                    TooltipIconButton(
                                        label = stringResource(R.string.alerts_dismiss),
                                        onClick = { data.dismiss() },
                                        icon = Icons.Outlined.Close,
                                        tint = contentColor,
                                    )
                                }
                            } else {
                                null
                            },
                    ) {
                        Text(text = data.visuals.message, style = MaterialTheme.typography.bodyMedium)
                    }
                },
            )
        }
    }
}
