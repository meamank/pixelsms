# Pixel SMS privacy policy

**Effective date: 2 December 2026**

Pixel SMS is a local Android application. It does not operate a server and does
not collect, transmit, sell, or share personal data.

## Summary

- No account or sign-in.
- No internet permission. The app cannot access the network.
- No analytics, crash reporting, advertising, or tracking SDKs.
- Messages, contacts, attachments, reminders, Finance data, and settings stay on
  your device.
- Android cloud backup is disabled for all Pixel SMS app data.
- Nothing is shared unless you explicitly copy, share, or open something.

## What the app stores

Pixel SMS stores the following on your device only:

- SMS and MMS conversations, including attachments cached by the app.
- A local message index used for search, categories, reminders, and Finance.
- Reminder and Finance data derived from your messages.
- App preferences such as theme, SIM choice, and notification settings.
- Optional contact names and photos fetched from Android's contacts provider.

This data lives in Pixel SMS's private app storage. Other apps cannot read it
without root access or a compromised device.

## What the app does not do

- It does not create an account or collect an email address or phone number.
- It does not send messages, contacts, attachments, or usage data to any server.
- It does not include advertising or analytics SDKs.
- It does not use the Android advertising ID.
- It does not use Firebase, Google Play services, Crashlytics, or similar
  services.
- It does not back up app data to Google Drive or any other cloud service.

## Permissions

Pixel SMS requests SMS, MMS, contacts, phone-state, notification, and biometric
permissions only to provide messaging features. Contacts and phone-state access
are optional. See the permissions table in [README.md](README.md#permissions).

## Sharing and external apps

When you choose to share a message, open a link, open an attachment, or copy
text, Android hands that content to the app you select. That app's privacy
policy applies from that point. Pixel SMS asks for confirmation before opening
links, email addresses, and phone numbers found in messages.

## Backups and device transfer

Android cloud backup is configured to exclude every Pixel SMS data domain. On
Android 12 and newer, direct device-to-device transfer is allowed so you can
move your data to a new phone without using a cloud service. Transfers are
handled by Android and your chosen cable/local transfer tool.

## Children

Pixel SMS is a general-purpose messaging app and does not knowingly collect
data from anyone, including children, because it does not collect data at all.

## Changes

If this policy changes, the updated version will be published in this
repository with a new effective date.

## Contact

Open an issue at <https://github.com/meamank/pixelsms/issues> for privacy
questions. For security reports, follow [SECURITY.md](SECURITY.md).
