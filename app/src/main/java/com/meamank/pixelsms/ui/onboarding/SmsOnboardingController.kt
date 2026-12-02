package com.meamank.pixelsms.ui.onboarding

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.sms.DefaultSmsAppChecker

/** Activity-owned launchers survive configuration changes through ActivityResultRegistry. */
internal class SmsOnboardingController(
    private val activity: ComponentActivity,
    private val onMessageAccessReady: () -> Unit
) {
    private val choices = activity.getSharedPreferences(PREFERENCES, 0)
    private var coreWasReady = false
    private var rolePickerUnavailable = false
    var state by mutableStateOf(SmsOnboardingState(SmsSetupStep.UNAVAILABLE))
        private set

    private val roleLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state = state.copy(busy = false, roleDeclined = !isDefault())
        refresh()
    }
    private val settingsLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state = state.copy(busy = false)
        refresh()
    }
    private val permissionsLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val editor = choices.edit()
        for ((permission, granted) in results) {
            editor.putBoolean(blockedKey(permission), !granted && !activity.shouldShowRequestPermissionRationale(permission))
        }
        editor.apply()
        state = state.copy(busy = false)
        refresh()
    }
    private val notificationsLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Both Allow and Don't allow finish this optional step. Never prompt again on every launch.
        choices.edit().putBoolean(NOTIFICATION_CHOICE, true)
            .putBoolean(blockedKey(Manifest.permission.POST_NOTIFICATIONS),
                !granted && !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
            .apply()
        state = state.copy(busy = false)
        refresh()
    }

    fun refresh() {
        val missing = MESSAGE_PERMISSIONS.filterNot(::hasPermission)
        val rationale = missing.filter { activity.shouldShowRequestPermissionRationale(it) }.toSet()
        val blocked = missing.filter { choices.getBoolean(blockedKey(it), false) && it !in rationale }.toSet()
        val notificationsEnabled = NotificationManagerCompat.from(activity).areNotificationsEnabled()
        if (notificationsEnabled && !choices.getBoolean(NOTIFICATION_CHOICE, false)) {
            choices.edit().putBoolean(NOTIFICATION_CHOICE, true).apply()
        }
        val default = isDefault()
        val coreReady = default && missing.isEmpty()
        if (coreReady && !choices.getBoolean(SETUP_COMPLETED, false)) {
            choices.edit().putBoolean(SETUP_COMPLETED, true).apply()
        }
        val next = SmsOnboardingPolicy.evaluate(
            available = roleAvailable(), isDefault = default,
            missingPermissions = missing, blockedPermissions = blocked, rationalePermissions = rationale,
            notificationsEnabled = notificationsEnabled,
            notificationChoiceMade = choices.getBoolean(NOTIFICATION_CHOICE, false),
            notificationNeedsSettings = Build.VERSION.SDK_INT < 33 ||
                hasPermission(Manifest.permission.POST_NOTIFICATIONS) ||
                choices.getBoolean(blockedKey(Manifest.permission.POST_NOTIFICATIONS), false),
            setupCompleted = choices.getBoolean(SETUP_COMPLETED, false)
        )
        state = next.copy(
            busy = state.busy, roleDeclined = state.roleDeclined,
            errorRes = state.errorRes,
            showRationale = next.showRationale || (next.step == SmsSetupStep.NOTIFICATIONS &&
                Build.VERSION.SDK_INT >= 33 && activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)),
            needsSettings = next.needsSettings || (next.step in listOf(SmsSetupStep.DEFAULT_APP, SmsSetupStep.READ_ONLY) && rolePickerUnavailable)
        )
        if (coreReady && !coreWasReady) onMessageAccessReady()
        coreWasReady = coreReady
    }

    fun primaryAction() {
        if (state.busy) return
        state = state.copy(errorRes = null)
        refresh() // Never launch a prompt based on a stale UI snapshot.
        when (state.step) {
            SmsSetupStep.DEFAULT_APP -> requestDefaultApp()
            SmsSetupStep.READ_ONLY -> requestDefaultApp()
            SmsSetupStep.MESSAGE_ACCESS -> {
                if (!isDefault()) { refresh(); return }
                if (state.needsSettings) openSettings(appSettingsIntent())
                else launch { permissionsLauncher.launch(state.missingPermissions.toTypedArray()) }
            }
            SmsSetupStep.NOTIFICATIONS -> {
                if (state.needsSettings) {
                    openSettings(notificationSettingsIntent())
                } else if (Build.VERSION.SDK_INT >= 33) {
                    // The preceding screen is the educational rationale and this tap is consent to ask.
                    launch { notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
            }
            SmsSetupStep.UNAVAILABLE -> refresh()
            SmsSetupStep.READY -> Unit
        }
    }

    fun skipNotifications() {
        if (state.step != SmsSetupStep.NOTIFICATIONS || state.busy) return
        choices.edit().putBoolean(NOTIFICATION_CHOICE, true).apply()
        refresh()
    }

    @Suppress("DEPRECATION")
    private fun requestDefaultApp() {
        if (isDefault()) { refresh(); return }
        if (rolePickerUnavailable) {
            openSettings(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            return
        }
        val intent = if (Build.VERSION.SDK_INT >= 29) {
            val roles = activity.getSystemService(RoleManager::class.java)
            if (!roles.isRoleAvailable(RoleManager.ROLE_SMS)) { refresh(); return }
            roles.createRequestRoleIntent(RoleManager.ROLE_SMS)
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, activity.packageName)
        }
        launch {
            try { roleLauncher.launch(intent) }
            catch (_: ActivityNotFoundException) {
                rolePickerUnavailable = true
                state = state.copy(busy = false, needsSettings = true, errorRes = R.string.setup_picker_unavailable)
            }
        }
    }

    private fun openSettings(intent: Intent) = launch { settingsLauncher.launch(intent) }

    private inline fun launch(action: () -> Unit) {
        state = state.copy(busy = true)
        try { action() }
        catch (_: ActivityNotFoundException) {
            state = state.copy(busy = false, errorRes = R.string.setup_settings_unavailable)
        } catch (_: SecurityException) {
            state = state.copy(busy = false, errorRes = R.string.setup_request_unavailable)
        }
    }

    private fun roleAvailable(): Boolean {
        val hasMessaging = activity.packageManager.hasSystemFeature(
            if (Build.VERSION.SDK_INT >= 33) PackageManager.FEATURE_TELEPHONY_MESSAGING else PackageManager.FEATURE_TELEPHONY
        )
        return hasMessaging && (Build.VERSION.SDK_INT < 29 ||
            activity.getSystemService(RoleManager::class.java).isRoleAvailable(RoleManager.ROLE_SMS))
    }

    private fun isDefault() = DefaultSmsAppChecker.isDefault(activity)
    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    private fun appSettingsIntent() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", activity.packageName, null))

    private fun notificationSettingsIntent() = if (Build.VERSION.SDK_INT >= 26) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
    } else appSettingsIntent()

    companion object {
        const val PREFERENCES = "sms_onboarding_device_choices"
        private const val NOTIFICATION_CHOICE = "notification_choice_made"
        private const val SETUP_COMPLETED = "message_setup_completed"
        private fun blockedKey(permission: String) = "blocked:$permission"
        val MESSAGE_PERMISSIONS = listOf(
            Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_MMS
        )
    }
}
