# Best Practices and Security Alignment Update: bubble actions and OTP notifications

Date: 7 November 2026. Priority: Medium. Areas: delivery callback integrity, notification actions, clipboard focus, guarded message writes, and reference-only persistence.

## Scope and implementation

SMS/MMS UI models now carry subscription identity, a best-effort active SIM display name, sent/network timestamps, and SMS address/error/status metadata. Unknown status values do not become Delivered; only an explicit complete status gets a double tick. Missing SIM data is shown as unavailable rather than guessed. No new permissions were added.

SMS delivery receipts use explicit, non-exported SmsDeliveredReceiver PendingIntents. These particular capabilities are mutable because Android telephony must attach its status-report PDU. Their fixed component, action and token/part URI prevent redirection. The receiver bounds PDU length, rejects ordinary/non-status PDUs, and validates identities against the existing private durable receipt store. The store contains only provider IDs, receipt status values, part indices, tokens and creation time. Multipart delivery needs complete successful reports for every part. Pending/failure reports never display delivered ticks. Role loss retains outcomes for reconciliation without resending. Finished/failed receipts are cleaned up; completed send records awaiting reports expire after 30 days on recovery.

OTP notification copy/delete capabilities are explicit, private and immutable. The code is read from the guarded system provider at action time; it is not put into PendingIntent extras or a local cache. A private, secure, translucent activity obtains window focus before using the clipboard, respecting modern Android clipboard restrictions. Copied data is sensitive. Delete rechecks current access and only deletes the exact incoming SMS if it still contains a contextual OTP; it never targets a thread or arbitrary provider. Swiping a notification does not delete its SMS. Lock-screen public notifications remain generic and reveal neither sender nor code.

The OTP card uses DecoratedCustomViewStyle with compact, expanded and heads-up RemoteViews. Copy/Delete buttons appear once in the custom view. The notification uses the existing high-importance channel; Android controls the header, duration, interruption policy and user notification settings. No overlay or full-screen-intent permission was added.

The six bubble actions are copy, forward, reminder, star/unstar, select, and info. Forwarding opens an editable SENDTO draft without transmitting. Attachment forwarding is explicitly unsupported, avoiding silent media loss. Batch deletion is confirmed and guarded by thread and transport. Stars persist only message identity/timestamp references, excluding content and addresses. These provider references are excluded from backup and transfer. WorkManager reminders store only a reference/date; their notifications are generic and open the referenced conversation. Scheduling is approximate and subject to Android background execution.

## Exact implementation diff

See `bubble-otp-implementation.patch` for the complete unified diff of production code, resources, manifest and tests. The changed files are listed below.

- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/pixelsms/data/messages/TelephonyMessageRepository.kt`
- `app/src/main/java/com/example/pixelsms/data/messages/MessageRepository.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/OtpCopyActivity.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/OtpDeleteReceiver.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SmsSender.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/OtpNotificationActions.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SmsSendAttemptStore.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/IncomingSmsNotifier.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SimNames.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SmsSendAttempt.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SmsTransport.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/OutgoingSmsStore.kt`
- `app/src/main/java/com/example/pixelsms/data/sms/SmsDeliveredReceiver.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/MessageActionStore.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/ConversationViewModel.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/SmsUiMapper.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/MessageActionPopup.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/MessageDetailsSheet.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/ConversationScreen.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/MessageReminders.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/ConversationAvatar.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/MessageBubble.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/ConversationMessage.kt`
- `app/src/main/java/com/example/pixelsms/ui/messages/OtpExtractor.kt`
- `app/src/main/java/com/example/pixelsms/ui/app/PixelSmsApp.kt`
- `app/src/main/res/drawable/info.xml`
- `app/src/main/res/drawable/check.xml`
- `app/src/main/res/drawable/select_message.xml`
- `app/src/main/res/drawable/star_filled.xml`
- `app/src/main/res/drawable/notification_bell.xml`
- `app/src/main/res/drawable/forward.xml`
- `app/src/main/res/drawable/done_all.xml`
- `app/src/main/res/drawable/delete.xml`
- `app/src/main/res/drawable/star_outline.xml`
- `app/src/main/res/drawable/copy.xml`
- `app/src/main/res/drawable/close.xml`
- `app/src/main/res/layout/notification_otp.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/xml/backup_rules.xml`
- `app/src/main/res/xml/data_extraction_rules.xml`
- `app/src/test/java/com/example/pixelsms/data/sms/SmsDeliveryStateTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/data/messages/TelephonyMessageRepositoryTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/data/sms/SmsSenderTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/data/sms/IncomingSmsNotifierTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/data/sms/OtpNotificationTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/data/sms/OtpReceiveIntegrationTest.kt`
- `app/src/androidTest/java/com/example/pixelsms/ui/messages/BubbleInteractionTest.kt`

## Verification

JVM tests cover delivery aggregation and conservative OTP extraction. Private-provider tests cover SIM/status mapping, denied access, exact OTP deletion, malformed/action URI handling and multipart/out-of-order delivery. Compose tests cover popup actions, selection, separate tick semantics and the details sheet. Synthetic screenshots were visually reviewed for the popup, details sheet, notification shade and heads-up notification in light/dark modes. An opt-in test restricted to the local SDK emulator checks real SMS receipt, foreground clipboard copying and deletion of a single injected synthetic OTP. No mobile-network SMS or physical-phone message was sent/deleted during this feature verification.

Official references: [SMS delivery callbacks](https://developer.android.com/reference/android/telephony/SmsManager), [custom notification constraints](https://developer.android.com/develop/ui/views/notifications/custom-notification), [heads-up notification behavior](https://developer.android.com/develop/ui/compose/notifications).

Final result: 34 JVM tests passed. Full emulator suite: 110 total, 108 passed, two checks skipped because their preconditions were absent. The emulator-only positive OTP receive/copy/delete test was enabled and passed. All 12 repository tests passed again after the last MMS unknown-SIM guard. Build and lint passed with zero lint errors. Synthetic preview notifications/messages were cleaned up by the test actions, the emulator’s original default SMS app and light-mode setting were restored, and the task-started emulator was stopped. Physical-phone installation remains pending because wireless debugging disconnected; no physical-phone messages were sent or deleted for these changes.

Phone follow-up: the connection was restored, the verified debug APK was installed successfully on the Motorola Edge 50 Neo, and MainActivity opened successfully. The app’s messages screen was checked without printing message contents.
