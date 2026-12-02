# Best Practices and Security Alignment Update

## Area and impact

High priority: protected WAP intake, private transfer-provider access, immutable carrier callbacks, and recovery across permission/role changes. This prevents arbitrary apps from staging carrier pushes, replacing callback identities or reading private transfer files.

## Scope

- `AndroidManifest.xml`: enabled protected MMS delivery, private transfer/result/retry components, scoped transfer URI grants, `READ_SMS`, and all four documented SENDTO schemes.
- `data/mms/`: decoder boundary, raw envelope spool, durable receipts, Telephony inbox writer, SIM-specific platform transport, worker recovery, transfer provider and notification retry receiver.
- `SmsComposeRequestParser.kt`: validates text-only drafts for MMS schemes and rejects subjects/attachments that this composer cannot represent.
- `IncomingSmsNotifier.kt` and `strings.xml`: generic received-message wording and an optional immutable retry action.
- `MainActivity.kt`: guarded recovery on launch, without requesting the SMS role or permissions.
- `app/build.gradle.kts` and `gradle/libs.versions.toml`: WorkManager 2.11.2 for durable work.
- `mmslib/` and bundled attribution: isolated Apache-licensed AOSP codec with parser bounds and reduced logging.

## Implementation

The external receiver requires Android's `BROADCAST_WAP_PUSH` permission and validates action, MIME type and envelope fields. Processing requires the current default SMS role and READ_SMS, RECEIVE_MMS and SEND_SMS permissions. No cached grant is treated as authority. Security errors are retained for recovery rather than causing message loss.

Transfer files live under the application's non-backed-up directory. The non-exported provider accepts only a canonical UUID under `/transfer/`, exposes no directory listing, requires an existing transfer file, and accepts only read or truncate-write modes. Platform API grants are per URI and revoked on completion or timeout. Untrusted filenames and content locations are never used as local file paths.

Carrier and retry PendingIntents target private receivers explicitly and are immutable. Callback results apply only to the current persisted token and phase; duplicate and late results are ignored. Carrier URLs are validated and passed to Android's MMS service, not followed by the app. Incoming intents are never redirected or forwarded.

The default SMS role is unchanged. No role request, runtime permission prompt or live SMS/MMS transmission is performed as part of verification.

## Diff and verification

The accompanying `mms-security-components.patch` contains unified additions for the new private IPC and transfer components. `aosp-mms-codec.patch` records the changes against the pinned upstream codec.

The `MmsPushTest`, `MmsReceiveTest`, `IncomingMmsStoreTest`, and existing SMS instrumentation suites verify the new boundary and the existing SMS behavior. Build and lint are run before delivery. Actual carrier interoperability remains a later device check once the user explicitly grants SMS access through onboarding.

Final result, 2026-10-26: build and lint passed; all 67 instrumentation tests passed on the connected device. ClearSMS remained the default SMS app; verification made no live carrier requests.
