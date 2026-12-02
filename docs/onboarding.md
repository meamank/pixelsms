# SMS access onboarding

`MainActivity` owns the activity-result launchers through `SmsOnboardingController`. `PixelSmsApp` displays `SmsOnboardingScreen` until the required access is available. `SmsOnboardingPolicy` determines the next step from a fresh Android snapshot.

## Flow

1. Explain the default SMS role. Only a tap launches Android's role picker. API 29+ uses `RoleManager.ROLE_SMS`; API 24–28 uses `ACTION_CHANGE_DEFAULT`. Unsupported devices/profiles show an unavailable screen.
2. After the role is held, request only missing READ_SMS, RECEIVE_SMS, SEND_SMS and RECEIVE_MMS permissions. Recoverable denials show educational text; a recorded denial without rationale offers app Settings. No prompt launches automatically after a denial or picker cancellation.
3. Offer notification access separately. API 33+ uses POST_NOTIFICATIONS; older versions or already-granted-but-disabled notifications use notification settings. Declining or selecting Not now completes this optional step without repeatedly asking on future launches.
4. Show the existing app shell when core message access is ready and the notification step is complete or unnecessary. Resume pending MMS work and reconcile saved SMS send results on a transition into core access.

`onResume` rechecks role and permissions, including after returning from Settings or after access was revoked elsewhere. UI snapshots never authorize repository or carrier operations; existing backend checks remain in force.

After initial message setup has completed, losing the default role now opens a read-only app shell instead of Step 1. A red error-container banner appears in the inbox and history with a Make default action. This action opens the system picker only on a user tap; cancelling keeps the banner and loaded session content visible.

## Stored choices

`sms_onboarding_device_choices.xml` records notification choice, denial history and whether message setup previously completed. It does not store permission grants or an onboarding-complete authorization flag. It is excluded from both cloud backup and device transfer so another device does not inherit stale denial history.

It also records `message_setup_completed` as navigation history. This flag permits only the read-only shell after role loss; it never authorizes provider access, receiving, sending or marking messages read. Current Android role and permission checks still authorize all those operations.

## Non-default session mode

The user chose session-only retention, with no local message cache. Inbox and currently loaded history snapshots remain in their view models. Provider observation, pagination and read-state writes stop while non-default. An access failure during role loss cannot overwrite the retained session snapshot. Restoring the role refreshes the loaded window from Telephony.

No message bodies are saved to preferences or a new database. If Android kills the process (including during permission revocation), those snapshots disappear. The app still shows the banner, with an empty-session explanation; history that was never loaded cannot be queried until PixelSMS is default again. Existing image previews may remain in memory; new attachment reads remain protected by the current access check.

Verified 26 October 2026: build and lint passed, all 30 JVM tests and the 91-test device run passed. Tests cover the banner and Make default callback, retained rows, hidden composer, empty-session text, observer cancellation, no read-only queries/writes, and resuming queries after restoration. Role transitions in these tests use fakes; the phone's actual default was not changed.

## Verification — 26 October 2026

- Build, JVM tests and lint passed. Thirteen onboarding policy tests cover role ordering, missing MMS access, recoverable/permanent denial, notification skipping and role loss.
- All five Compose screen tests passed on the connected physical device using fake callbacks. The initial harness startup race was corrected with the current Compose test rule and explicit idle synchronization.
- The existing 67 SMS/MMS instrumentation tests passed in the regression run.
- Visually inspected the first onboarding screen. Opened Android's real picker, verified Pixel SMS was listed, and cancelled it. ClearSMS (`app.clearsms`) remained the default.
- No actual role grant, runtime permission grant, SMS send or carrier MMS download was performed during verification.

The inbox and conversation screens now use the unified Telephony message repository. See `live-messages.md` for paging, lifecycle handling and verification. They remain gated until the user grants the required access through this flow.

## Default-role detection fix

After the user selected PixelSMS, Android granted the SMS role and its permissions, but Step 1 remained visible. The original Telephony default-package lookup was package-visibility-dependent and lacked its documented SMS_DELIVER query declaration.

`DefaultSmsAppChecker` now checks `RoleManager.isRoleHeld(ROLE_SMS)` on API 29+, retaining the Telephony comparison only on older Android releases. Onboarding, SMS access and both MMS guards share this check. A narrow SMS_DELIVER manifest query also declares the documented package-discovery capability; no broad package visibility permission is added.

Verified on the connected phone with PixelSMS already selected: onboarding advanced to the populated inbox without an access or load error. The role and existing grants were preserved. Build, lint and 25 JVM tests passed; the 86-test device regression run completed successfully. Notification-denial coverage is conditional because notification access is now granted by the role.
