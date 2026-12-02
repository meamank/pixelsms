# Best Practices and Security Alignment Update: SMS UI completion

Date: 7 November 2026. Priority: Medium. Area: validated navigation, guarded provider actions, explicit submission, optional permissions, and sensitive clipboard data.

Notification navigation accepts only an exact positive numeric SMS/MMS message URI. MainActivity handles both creation and new intents, stores only the pending navigation URI, and resolves its thread through the freshly guarded repository. No incoming intent initiates a send or deletion; caller-supplied nested intents, components and URI grants are not forwarded. Notification PendingIntents remain explicit and immutable and now reuse MainActivity with SINGLE_TOP.

New delete/unread operations recheck current default-role/read access at invocation. Single-message deletion binds its transport-specific ID and thread. Thread/message deletion requires an explicit in-app confirmation. Search uses bound literal LIKE arguments and bounded batches; it never performs a local import. Clearing access clears search results, and read-only mode performs no provider search or writes.

SMS submission uses the previously validated SmsSender transport. The UI prevents duplicate taps and unconsumed success results from resubmitting; rotation has no send side effect. External SENDTO remains a draft until Send is tapped. Phone permission is optional, used only to list SIMs, with a settings fallback after denial. The system SMS default is usable without it. Clipboard copies are marked sensitive to suppress content previews on supporting Android versions.

Changed classes: MainActivity, IncomingSmsNotifier, TelephonyMessageRepository, MessageRepository, MessageSearch, SmsSendViewModel, SmsSimSelector, ConversationViewModel, ConversationScreen, ComposeSmsActivity, ComposeSmsScreen, PixelSmsApp, MessagesScreen, MessageBubble, ConversationComposer, MessageClipboard. Manifest change: optional READ_PHONE_STATE. No dependencies or exported components were added.

`messaging-security-components.patch` contains exact unified diffs for notification configuration, validated MainActivity navigation, optional permission, new guarded provider methods/search and the sensitive clipboard helper. Navigation and UI integration are described above; this is a security-focused diff, not a whole-feature patch.

Validation covers URI rejection, denied provider writes, cross-thread/transport deletion isolation, literal search input, read-only action suppression, duplicate send taps and explicit submission errors. Provider and mutation tests use private synthetic data. A separate opt-in read-only probe checks only the exact SMS sent to the user-authorized test number; it never sends or changes a message. Carrier handoff was verified as Sent, not delivery-confirmed.
