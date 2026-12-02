# MMS receiving before onboarding

The receive backend is implemented. The subsequent onboarding and live-message UI work is documented in `onboarding.md` and `live-messages.md`. The inbox and conversation UI now read SMS/MMS from Telephony after the user grants access.

## Flow

1. `MmsDeliverReceiver` accepts only the platform's MMS WAP delivery action and MIME type. Android protects it with `BROADCAST_WAP_PUSH`; it checks the current default app and `RECEIVE_MMS` permission too.
2. A periodic recovery job is committed before `MmsPushStore` atomically saves the raw envelope in `noBackupFilesDir`. The one-time worker then processes the queue. This is temporary transfer storage, not a duplicate message database.
3. `MmsCodec` decodes notification, delivery-report and read-report PDUs. Relative expiry is anchored to original receipt time, rather than moving on every retry. AOSP parser allocations, nesting, part count, header count and integer lengths are bounded.
4. `IncomingMmsStore` creates an unread notification row in the Telephony MMS inbox, including the sender and subscription. The content location and subscription identify repeated notifications. Delivery/read reports are retained separately and associated with an outgoing message's thread when present.
5. `AndroidMmsTransport` uses `SmsManager` for the original subscription. It does not choose a different SIM when the original is missing. Android handles the carrier APN/network. PixelSMS performs no direct HTTP requests and does not enable global auto-persist settings.
6. A private provider exposes one random transfer URI to the platform through temporary grants. Download callbacks are immutable and explicit, and their result is saved before work resumes, including when the SMS role was revoked in the meantime.
7. The writer saves text and binary parts and replaces addresses while keeping the row in notification state. Only after all writes succeed does it change the same row to a received MMS. Interrupted writes replace partial parts; a completed row is never inserted again or overwritten on replay.
8. After committing the received message, PixelSMS sends `M-NotifyResp.ind` through the platform MMS service, explicitly disabling requested delivery reporting. Download and acknowledgement attempts have separate counters. An acknowledgement failure never redownloads an already-stored message.
9. Finished work revokes transfer grants and removes temporary files. Failed envelopes are retained with a machine-readable reason. Download failures offer a private, immutable Retry notification action. Expired, malformed, oversized or unidentified-SIM envelopes are retained without repeatedly contacting a carrier.

## Recovery and bounds

- A single worker mutex serializes provider changes, including cancellation/replacement of a worker when a callback arrives.
- Workers use exponential backoff, with periodic recovery and app-start recovery as additional entry points. No worker waits for a carrier callback.
- Transfer timeouts: ten minutes; automatic download attempts: four; acknowledgement attempts: three.
- Download parsing limit: 10 MiB; maximum total parts: 128; maximum nested multipart depth: eight; maximum header count: 512.
- All provider and transport operations run off the main thread. Role and runtime permission checks precede processing and carrier submission; provider security errors remain recoverable.
- No message bodies, sender addresses, download locations or raw PDUs are written to application logs.
- Received attachments remain inert bytes in Telephony. This change does not execute SMIL, render HTML or launch attachment URLs.

## Vendored codec

Source: AOSP Messaging, revision `de315b762312dd1a5d2bbd16e62ef2bd123f61e5`:
https://android.googlesource.com/platform/packages/apps/Messaging/+/de315b762312dd1a5d2bbd16e62ef2bd123f61e5/

The isolated `com.example.pixelsms.mmslib` package includes the PDU codec and MIME constants, but excludes AOSP's legacy provider persister, networking and SQL helpers. Copyright headers are preserved. The Apache 2.0 license and attribution are packaged in `app/src/main/assets/third_party/mms/`.

Local codec changes: package relocation; per-instance multipart parser state; original-receipt-based expiry; bounded lengths, nesting, parts and headers; safe handling of malformed input assertions; redacted charset error logging; explicit report-allowed encoding for notification acknowledgements.

## Verification limits

Verified on 2026-10-26: debug APK build and lint completed successfully; all 67 SMS/MMS instrumentation tests passed on the connected physical device. ClearSMS (`app.clearsms`) remained the default SMS app. No live messages were sent or downloaded.

Device tests use encoded MMS fixtures, a fake carrier transport and an isolated in-memory provider. They do not send messages, download from a carrier or mutate the phone's real SMS/MMS inbox. They cover decode/compose, text and binary persistence, interrupted writes, duplicate notifications/reports, separate SIMs, group participants, callback replay, role loss, expiration, bounded retries and transfer-provider access.

Live carrier reception still needs verification after the user grants the default SMS role and runtime permissions. Carrier APN configuration, mobile-data behavior and actual acknowledgement interoperability cannot be established by synthetic tests. MMS sending with user attachments and MMS presentation in the real inbox are separate features, not claims made by this backend change.
