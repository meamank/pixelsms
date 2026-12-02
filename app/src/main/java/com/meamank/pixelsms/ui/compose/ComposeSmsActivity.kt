package com.meamank.pixelsms.ui.compose

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.sms.SmsComposeRequest
import com.meamank.pixelsms.data.sms.SmsComposeRequestParser
import com.meamank.pixelsms.ui.theme.PixelSmsTheme

/** External SENDTO entry point. No SMS is sent by processing an intent. */
class ComposeSmsActivity : ComponentActivity() {
    private var request by mutableStateOf<SmsComposeRequest?>(null)
    private var pendingRequest by mutableStateOf<SmsComposeRequest?>(null)
    private var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request = if (savedInstanceState?.containsKey(STATE_RECIPIENT) == true) {
            SmsComposeRequest(
                recipient = savedInstanceState.getString(STATE_RECIPIENT).orEmpty(),
                body = savedInstanceState.getString(STATE_BODY).orEmpty()
            )
        } else {
            SmsComposeRequestParser.parse(intent)
        }
        if (request == null) {
            finish()
            return
        }
        revision = savedInstanceState?.getInt(STATE_REVISION) ?: 0
        if (savedInstanceState?.containsKey(STATE_PENDING_RECIPIENT) == true) {
            pendingRequest = SmsComposeRequest(
                savedInstanceState.getString(STATE_PENDING_RECIPIENT).orEmpty(),
                savedInstanceState.getString(STATE_PENDING_BODY).orEmpty()
            )
        }

        enableEdgeToEdge()
        setContent {
            PixelSmsTheme {
                request?.let { currentRequest ->
                    key(revision) {
                        ComposeSmsScreen(request = currentRequest, onBack = ::finish, onSubmitted = { uri ->
                            startActivity(Intent(this, com.meamank.pixelsms.MainActivity::class.java).apply {
                                data = uri
                                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            })
                            finish()
                        })
                    }
                }

                pendingRequest?.let { replacement ->
                    AlertDialog(
                        onDismissRequest = { pendingRequest = null },
                        title = { Text(stringResource(R.string.sms_compose_replace_title)) },
                        text = { Text(stringResource(R.string.sms_compose_replace_description)) },
                        confirmButton = {
                            TextButton(onClick = {
                                request = replacement
                                revision++
                                pendingRequest = null
                            }) {
                                Text(stringResource(R.string.sms_compose_replace))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingRequest = null }) {
                                Text(stringResource(R.string.sms_compose_keep_draft))
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val parsedRequest = SmsComposeRequestParser.parse(intent) ?: return
        pendingRequest = parsedRequest
    }

    override fun onSaveInstanceState(outState: Bundle) {
        request?.let {
            outState.putString(STATE_RECIPIENT, it.recipient)
            outState.putString(STATE_BODY, it.body)
        }
        outState.putInt(STATE_REVISION, revision)
        pendingRequest?.let {
            outState.putString(STATE_PENDING_RECIPIENT, it.recipient)
            outState.putString(STATE_PENDING_BODY, it.body)
        }
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val STATE_RECIPIENT = "compose.recipient"
        const val STATE_BODY = "compose.body"
        const val STATE_REVISION = "compose.revision"
        const val STATE_PENDING_RECIPIENT = "compose.pending.recipient"
        const val STATE_PENDING_BODY = "compose.pending.body"
    }
}
