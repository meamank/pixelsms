# Live inbox and conversation history

The production inbox and history now read Android's SMS/MMS providers. Sample conversations remain as development fixtures but are not used by either screen or navigation. No local message database or background import is added.

## Data and paging

`data/messages/TelephonyMessageRepository.kt` reads the unified `content://mms-sms/conversations?simple=true` thread index. It resolves participant addresses in batches and checks unread received messages in both providers, including older unread MMS. The first inbox page contains up to 30 threads; later pages load on scrolling or the Load more action.

AOSP's simple-thread endpoint ignores the requested secondary sort. The reader scans the boundary-date group while retaining only a page plus one candidate, then applies a deterministic date/ID key. Equal thread dates therefore cannot cause missing or repeated conversations between pages.

History merges separately queried SMS and MMS pages, initially up to 100 messages. MMS seconds are normalized to milliseconds. Pagination keys contain timestamp, transport and provider ID, including the case where an SMS timestamp falls between MMS second boundaries. Identity keys include transport so an SMS and MMS with the same numeric ID never collide.

SMS drafts and MMS delivery/read reports are excluded from history bubbles. MMS text and image previews are displayed; other attachment types are listed. SMIL is ignored and HTML text is converted to plain text without launching external content. Image decoding runs on IO and samples down to a bounded thumbnail from an internally constructed `content://mms/part/...` URI.

## Screen state

- `MessagePaging.kt` cancels superseded requests, rejects stale results, deduplicates pages and refreshes the full loaded window after provider changes. Read failures preserve rows; security failures clear message data.
- `MessagesViewModel.kt` and `ConversationViewModel.kt` own observation and loading jobs. Lifecycle start/stop effects run observation only while the relevant screen is foregrounded. Explicit permission repair still uses the onboarding gate. After completed setup, default-role loss instead pauses all provider access and shows already-loaded session snapshots with a Make default banner; see `onboarding.md`.
- Navigation uses the real thread ID. Conversation metadata is queried directly, independent of whether its inbox page is loaded, and resolves again after recreation.
- The history list is reversed internally, with the latest message at index zero. Date headers remain above their local-calendar-day groups. Older-page appends preserve existing message anchors; new arrivals follow the bottom only while the user is following the latest messages.
- Only loaded incoming messages in the open thread are marked read/seen. Updates are bound to the thread, transport, message IDs and incoming type. Outgoing, unloaded and other-thread rows are untouched.
- Empty, initial-loading, older-page-loading and retry states are distinct. Failed/queued/sending messages and SMS delivery failures are displayed separately from successful sends.

## Messaging completion — 7 November 2026

Replies and new single-recipient text messages use the existing guarded `SmsSender`. Submission is distinct from a sent radio callback and delivery. Draft text clears after successful submission only; failure preserves it. A per-thread ViewModel prevents duplicate taps during submission and does not retry automatically. The external SENDTO activity remains a draft until the user taps Send. A successful new-message submission opens its real provider thread.

`SmsSimSelector` uses the phone's SMS default without Phone permission. Listing and choosing another active SIM is optional and requests READ_PHONE_STATE only from that user action. A missing default SIM disables sending until a SIM is selected. Selecting a SIM never sends a message.

Inbox search uses a 300 ms debounce, cancels superseded queries, and queries matching SMS rows, MMS text/subject rows, and recipient addresses in the system providers. It streams partial results, bounds batches and keeps at most 100 matching conversations. SQL wildcard characters in search input are escaped and bound. Binary attachments are never opened during search. In read-only mode it searches only loaded inbox previews and addresses. Opening a match opens the conversation at its latest messages.

The connected category filters use conservative display hints: numeric participants are Personal, transaction keywords are Transactions, and promotion keywords are Promotions. Unknown senders stay in All. These hints use the latest preview and are not finance extraction or guaranteed classifications.

Notification taps accept only an exact positive-ID `content://sms/ID` or `content://mms/ID`, resolve the real thread behind the access guard, and navigate without sending or mutating an intent-supplied target. Loaded incoming-message notifications are dismissed when their conversation opens.

Conversation overflow offers Mark unread and confirmed permanent thread deletion. Long-press offers copying, putting text in the composer, and confirmed deletion of one message. Provider writes recheck access and bind the selected thread and transport. Mark unread stops read observation before writing, then returns to the inbox. OTP codes with explicit verification context get a Copy code chip. Copied message text is marked sensitive; links allow only web, mail and telephone URLs.

Messages continue to live exclusively in the system SMS/MMS stores. Conversation draft UI state survives navigation/rotation; no local message cache or import was introduced.

## Remaining product boundaries

This completes the current single-recipient SMS scope. Outgoing MMS/group messages, multimedia playback, contact-name lookup, RCS, and user-defined categories are not implemented. Received MMS text and image thumbnails remain supported. The Finance and Reminders tabs are still placeholders for the next feature phase.

## Verification — 26 October 2026

Debug build and lint passed. All 21 JVM tests and all 85 device instrumentation tests passed. New coverage includes mixed SMS/MMS pagination with equal IDs/timestamps, MMS-only threads, unread aggregation, report/draft exclusion, part mapping, guarded read updates, refresh races, stale reads, provider errors and visible history-anchor preservation.

Provider tests use a private in-memory SQLite provider; screen tests use synthetic UI data. No tests read or mutate the phone's actual inbox, send messages or change the SMS role. The debug build is installed on the connected device. ClearSMS remained the default during verification, so an end-to-end read of this phone's real inbox awaits the user's onboarding grants.

Subsequent verification after the user's PixelSMS role grant: corrected shared default-role detection, installed the fix, and confirmed the real inbox renders without an access/load error. Message contents were not printed in diagnostic output. See `onboarding.md` for the role-detection fix.

## Completion verification — 7 November 2026

Final debug build, lint, and all 32 JVM tests passed. The final device run covered 100 tests: 99 passed and the notification-denied case was skipped because notification permission was already granted. The live opt-in probe confirmed the exact authorized test SMS was recorded as Sent and found by provider-side search. It did not submit another SMS. Exactly one real SMS was sent through the compose UI to the previously authorized number; radio Sent does not establish recipient delivery.

All delete/unread tests used a private in-memory provider. No existing phone message was deleted. The device retained PixelSMS as default. The latest build is installed. Lint has zero errors and 36 warnings; existing and advisory warnings remain.

Security notes and focused diffs: `messaging-security-alignment.md` and `messaging-security-components.patch`.

## Bubble actions and OTP presentation — 7 November 2026

Bubbles show the provider message SIM name alongside device-local time. Sent messages show one tick; only confirmed delivered SMS show two. Multipart sends require successful delivery reports for every part. Old messages with no report remain Sent. Delivery reports are requested for new SMS and reconciled across process/role changes without resending. Provider subscription IDs without an accessible name are labeled as a subscription reference; unknown SIMs are shown as unavailable.

Tapping a bubble opens copy, forward, reminder, star, selection, and info actions. The info action opens a Material bottom sheet with SIM, address, sent/received dates and delivery status. Selection supports copy, forwarding text, and confirmed deletion. Stars store references only. Reminders use delayed WorkManager tasks and generic notifications; Android may delay them in the background.

Incoming OTP SMS get a compact card with the code, sender, Copy and Delete. Android renders its notification-shade and heads-up presentation; it honors user channel/DND settings. A private focused activity copies the current code; the private delete action verifies and removes only its incoming OTP SMS. Lock-screen public content is redacted.

Validation: 34 JVM tests passed; the final full emulator suite covered 110 tests, with 108 passing and two condition-dependent tests skipped. The opt-in emulator-only incoming SMS integration copied the synthetic OTP through the actual focused activity and deleted only that SMS through the notification action. Genuine status-report PDU parsing, multipart delivery, SIM/status mapping, popup selection and details UI were covered. Popup, details sheet, notification shade and heads-up previews were visually inspected. No real mobile-network SMS or physical-phone messages were sent/deleted for this feature verification.

Build and lint pass. Physical-phone installation is pending because wireless debugging disconnected after briefly reconnecting. The debug APK is available at `app/build/outputs/apk/debug/app-debug.apk`. Security notes and complete diff: `bubble-otp-security-alignment.md` and `bubble-otp-implementation.patch`.

Phone follow-up: the connection was restored, the verified debug APK was installed successfully on the Motorola Edge 50 Neo, and MainActivity opened successfully. The app’s messages screen was checked without printing message contents.

Long-press update: the message action menu now opens only on a long press. Normal taps toggle selection only when selection mode is already active. The icon strip was replaced with a rounded vertical menu containing Forward, Copy, Star, Delete, Select more, Info and Set reminder. Delete retains confirmation and Info retains the details sheet. The menu fits the window and scrolls in short layouts. Focused phone interaction tests verify normal tap versus long press, details and selection.
