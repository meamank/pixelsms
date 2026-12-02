package com.meamank.pixelsms

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.meamank.pixelsms.ui.app.PixelSmsApp
import com.meamank.pixelsms.ui.theme.PixelSmsTheme
import com.meamank.pixelsms.data.prefs.AppearanceSettings
import com.meamank.pixelsms.data.prefs.ThemeMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.data.mms.MmsWork
import com.meamank.pixelsms.data.messages.ScheduledSendScheduler
import com.meamank.pixelsms.data.alerts.ReminderDueScheduler
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import com.meamank.pixelsms.data.sms.SmsSender
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.meamank.pixelsms.ui.onboarding.SmsOnboardingController
import com.meamank.pixelsms.data.messages.TelephonyMessageRepository
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.finance.FinanceSync
import com.meamank.pixelsms.ui.finance.FinanceViewModel
import com.meamank.pixelsms.ui.finance.FinanceViewModelFactory
import com.meamank.pixelsms.ui.alerts.RemindersViewModel
import com.meamank.pixelsms.ui.alerts.RemindersViewModelFactory
import com.meamank.pixelsms.ui.messages.MessagesViewModel
import com.meamank.pixelsms.ui.messages.ConversationViewModel

class MainActivity : FragmentActivity() {
    private var pendingFinance by mutableStateOf(false)
    private var pendingReminders by mutableStateOf(false)
    private var pendingMessage by mutableStateOf<Uri?>(null)
    private fun messageUri(intent: Intent): Uri? = intent.data?.takeIf(TelephonyMessageRepository::isMessageUri)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingMessage = messageUri(intent)
        pendingFinance = intent.data?.toString() == "pixelsms://finance"
        pendingReminders = intent.data?.toString() == "pixelsms://reminders"
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pending-finance",pendingFinance)
        outState.putBoolean("pending-reminders",pendingReminders)
        pendingMessage?.let { outState.putString("pending-message", it.toString()) }
        super.onSaveInstanceState(outState)
    }
    private lateinit var onboarding: SmsOnboardingController
    private val repository by lazy { TelephonyMessageRepository(applicationContext) }
    private val financeContainer by lazy { FinanceContainer.get(applicationContext) }
    private val messageFactory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
                MessagesViewModel::class.java -> MessagesViewModel(repository) as T
                ConversationViewModel::class.java -> ConversationViewModel(repository) as T
                else -> throw IllegalArgumentException("Unsupported message view model")
            }
        }
    }
    private val financeViewModel: FinanceViewModel by viewModels { FinanceViewModelFactory(financeContainer) }
    private val remindersViewModel: RemindersViewModel by viewModels { RemindersViewModelFactory(financeContainer) }
    private val messagesViewModel: MessagesViewModel by viewModels { messageFactory }
    private val conversationViewModel: ConversationViewModel by viewModels { messageFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingMessage = if (savedInstanceState != null) savedInstanceState.getString("pending-message")?.let(Uri::parse)
            ?.takeIf(TelephonyMessageRepository::isMessageUri) else messageUri(intent)
        pendingFinance = savedInstanceState?.getBoolean("pending-finance") ?: (intent.data?.toString() == "pixelsms://finance")
        pendingReminders = savedInstanceState?.getBoolean("pending-reminders") ?: (intent.data?.toString() == "pixelsms://reminders")
        onboarding = SmsOnboardingController(this, ::resumeMessageWork)
        onboarding.refresh()
        enableEdgeToEdge()
        setContent {
            val appearance = remember { AppearanceSettings.get(applicationContext) }
            val themeMode by appearance.themeMode.collectAsStateWithLifecycle()
            PixelSmsTheme(
                darkTheme = when (themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                },
            ) {
                PixelSmsApp(financeViewModel=financeViewModel,openFinance=pendingFinance,onFinanceOpened={pendingFinance=false},onboarding = onboarding, messagesViewModel = messagesViewModel,
                    conversationViewModel = conversationViewModel, pendingMessage = pendingMessage,
                    resolveMessageThread = repository::threadForMessage, onMessageHandled = { pendingMessage = null },
                    financeContainer = financeContainer, remindersViewModel = remindersViewModel,
                    openReminders = pendingReminders, onRemindersOpened = { pendingReminders = false })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::onboarding.isInitialized) onboarding.refresh()
    }

    override fun onStop() {
        super.onStop()
        // A revealed balance lasts only while Finances is in the foreground.
        if (!isChangingConfigurations) financeContainer.balanceVisibility.conceal()
    }

    private fun resumeMessageWork() {
        FinanceSync.enqueue(applicationContext)
        MmsWork.resume(applicationContext)
        ReminderDueScheduler.ensure(applicationContext)
        ScheduledSendScheduler.ensure(applicationContext)
        lifecycleScope.launch {
            if (SmsAccessChecker(applicationContext).checkAccess().canSendMessages) {
                try { SmsSender(applicationContext).reconcileSendResults() }
                catch (exception: Exception) {
                    android.util.Log.w("PixelSMS", "SMS receipt recovery failed (${exception.javaClass.simpleName})")
                }
            }
        }
    }
}
