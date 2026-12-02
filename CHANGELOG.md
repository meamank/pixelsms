# Changelog

All notable changes to Pixel SMS are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0] — 2026-12-02

First public release.

### Added

- SMS and MMS messaging with group MMS, attachments, and dual-SIM support.
- Conversation list with Personal / Transactions / Promotions categories,
  search, unread filtering, archive, blocking, and muting.
- Long-press multi-select with mark read, select all, archive, delete, and undo.
- Drafts, scheduled sending, and a scheduled-message manager.
- OTP detection with one-tap copy from notifications and conversations.
- Copy a sender's phone number from the conversation menu.
- Confirmation dialog before opening links, email addresses, and phone numbers
  inside messages.
- Reminders with manual creation, message lookup, due notifications, search,
  and sort.
- Offline Finance dashboard built from bank SMS: accounts, credit cards,
  balances, monthly spend, transactions, recharges, and merchant categories.
- Overview layout choice between cards and a compact grouped list.
- Optional biometric unlock for Finance balances.
- Material 3 theming with light, dark, and system modes.
- Grouped Settings-style card lists across Settings and Finance.
- Onboarding for default-SMS role, message access, and notifications.

### Privacy

- No `INTERNET` permission, accounts, analytics, ads, or cloud sync.
- Android cloud backup excludes all app data; device-to-device transfer is
  still available on Android 12+.
- All message parsing, categorisation, and Finance rules run on device.

### Fixed

- Copying an OTP from a heads-up notification or the notification shade no
  longer brings Pixel SMS to the foreground.

[Unreleased]: https://github.com/meamank/pixelsms/compare/v1.0...HEAD
[1.0]: https://github.com/meamank/pixelsms/releases/tag/v1.0
