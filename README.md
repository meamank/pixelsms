# Pixel SMS

**A private, offline-first SMS & MMS messenger for Android.**

[![CI](https://github.com/meamank/pixelsms/actions/workflows/ci.yml/badge.svg)](https://github.com/meamank/pixelsms/actions/workflows/ci.yml)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/meamank/pixelsms?display_name=tag&sort=semver)](https://github.com/meamank/pixelsms/releases)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3ddc84.svg)](https://developer.android.com/about/versions/nougat)

Pixel SMS is a full replacement for your phone's messaging app, built around a
simple rule: **your messages are yours**. There is no account, no cloud, no
analytics, no advertising, and no network permission at all.

> The app does not hold `android.permission.INTERNET`. It cannot upload your
> messages, contacts, attachments, or usage data even if it tried.

---

## Table of contents

- [Why Pixel SMS](#why-pixel-sms)
- [Offline by design](#offline-by-design)
- [Private by design](#private-by-design)
- [Features](#features)
- [Screenshots](#screenshots)
- [Install](#install)
- [Building from source](#building-from-source)
- [Releasing](#releasing)
- [F-Droid](#f-droid)
- [Permissions](#permissions)
- [Data, backup and export](#data-backup-and-export)
- [Verify the privacy claims](#verify-the-privacy-claims)
- [Project structure](#project-structure)
- [Contributing](#contributing)
- [Security](#security)
- [License](#license)

---

## Why Pixel SMS

Most SMS apps ask for network access, bundle analytics SDKs, sync messages to a
server, or show ads. Pixel SMS takes the opposite approach:

| | Pixel SMS | Typical messaging app |
| --- | --- | --- |
| Internet permission | **No** | Often yes |
| Account / sign-in | **No** | Often yes |
| Cloud sync | **No** | Often yes |
| Analytics / crash reporting | **No** | Often yes |
| Ads | **No** | Sometimes |
| Messages stored on device | **Yes, only** | Often mirrored to a server |
| Open source | **GPL-3.0-or-later** | Rarely |
| Works in airplane mode | **Yes** | Partially |

Pixel SMS is a normal Android SMS/MMS app: it becomes your default messaging
app, reads and writes the system SMS/MMS provider, handles incoming and outgoing
messages, and stores its own local index for fast search and features such as
Finance and Reminders.

---

## Offline by design

Everything that can happen on the phone happens on the phone.

- **No network permission.** The merged manifest contains no
  `android.permission.INTERNET`. The app cannot open a socket.
- **Local parsing.** OTP detection, bank/transaction parsing, merchant
  categorisation, reminders, and message classification all run against
  bundled rules and local data.
- **No remote assets.** Fonts, icons, bank logos, and rule files are bundled in
  the APK.
- **No cloud features.** No sync, no backup service, no remote configuration,
  no remote feature flags.
- **Works offline.** Reading, searching, composing, scheduling, reminders, and
  Finance all work with no connectivity. MMS still needs your carrier's
  multimedia service, exactly like any other SMS app.
- **Links open only after confirmation.** Tapping a link, email address, or
  phone number in a message shows a dialog first, and the external app is
  launched only if you confirm.

`ACCESS_NETWORK_STATE` is contributed by AndroidX WorkManager so it can read
connectivity state; it does **not** grant network access. Pixel SMS does not
use it to send or receive data.

---

## Private by design

- **No account, no identifier.** There is no sign-up, device fingerprint, or
  advertising ID usage.
- **No telemetry.** No analytics, crash reporting, attribution, or usage
  counting.
- **No ads.** No ad SDKs and no promotional content.
- **Local storage only.** Messages, attachments, contacts cache, Finance data,
  and preferences live in the app's private sandbox (`/data/data/com.meamank.pixelsms`).
- **Cloud backup is disabled for app data.** Android cloud backup rules exclude
  the database, preferences, and files. Direct device-to-device transfer is
  still allowed so you can move to a new phone without a cloud service.
- **No hidden network fallbacks.** There are no WebViews, remote images, or
  telemetry endpoints.
- **Explicit sharing.** Message content leaves the app only when you copy it,
  share it, or open a link/attachment through Android's own chooser.
- **Open source.** You can audit every line, build the APK yourself, and compare
  it with the release.

Pixel SMS is not a secure-messaging app: SMS and MMS are carried by your mobile
operator and are not end-to-end encrypted. Pixel SMS protects what happens
*after* the message reaches your phone.

---

## Features

### Messaging

- SMS and MMS, including group MMS and picture/audio/video attachments
- Dual-SIM support with per-SIM sending and configurable default SIM
- Conversation list with Personal / Transactions / Promotions categories
- Search across conversations and messages
- Unread filtering and unread-only state that survives navigation
- Long-press multi-select with mark read, archive, delete, and select all
- Swipe actions, archived conversations, and undo for destructive actions
- Block senders and mute notifications per conversation
- Drafts, scheduled sending, and a scheduled-message manager
- Delivery and read-state indicators
- OTP detection with one-tap copy from the notification and the conversation
- Copy a sender's phone number from the conversation menu
- Link, email, and phone-number confirmation before opening

### Reminders

- Turn a message into a reminder, or create one manually
- Due-date notifications
- Search, filter, and sort reminders
- Local evidence and message lookup for each reminder

### Finance (optional, fully offline)

- Builds an account and credit-card overview from bank SMS alerts
- Monthly spend, income, and transaction history
- Per-account and per-card detail screens
- Recharges and merchant categories
- Bundled bank/payment logos with a trademark notice
- Cards or compact list layout for the Overview
- Optional biometric unlock for balances
- All parsing and categorisation happens on device

### Appearance and accessibility

- Material 3 design with light, dark, and system themes
- Grouped, Settings-style card lists throughout Finance and Settings
- Configurable notification behaviour
- English and system-language support
- No trackers, so the app stays fast and quiet

---

## Screenshots

| Conversations | Conversation | Finance |
| --- | --- | --- |
| ![Conversations](fastlane/metadata/android/en-US/images/phoneScreenshots/1.png) | ![Conversation](fastlane/metadata/android/en-US/images/phoneScreenshots/2.png) | ![Finance](fastlane/metadata/android/en-US/images/phoneScreenshots/3.png) |

---

## Install

### F-Droid

F-Droid inclusion is in preparation. The metadata and Fastlane listing are in
this repository, so the app can be built and signed by F-Droid's build server.

<!-- Replace with the real badge once the app is published:
[![Available on F-Droid](https://fdroid.gitlab.io/artwork/badge/get-it-on.png)](https://f-droid.org/packages/com.meamank.pixelsms/)
-->

### GitHub Releases

Download the latest signed APK from
[Releases](https://github.com/meamank/pixelsms/releases). Each release includes
the APK and its SHA-256 checksum.

> Releases are signed with a project release key. F-Droid builds are signed with
> F-Droid's key, so Android treats them as different signers. Pick one source and
> stick with it, or uninstall before switching.

### Requirements

- Android 7.0 (API 24) or newer
- A device with telephony for SMS/MMS (tablets can install the app but need a
  messaging-capable SIM for sending)

---

## Building from source

### Requirements

- JDK 17 or newer (JDK 21 recommended)
- Android SDK with **API 37** platform and matching build tools
- Git

### Debug build

```bash
git clone https://github.com/meamank/pixelsms.git
cd pixelsms
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Unit tests

```bash
./gradlew :app:testDebugUnitTest
```

### Instrumentation tests

```bash
./gradlew :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.meamank.pixelsms.test/androidx.test.runner.AndroidJUnitRunner
```

### Signed release build

1. Copy the signing template and fill in your keystore:

   ```bash
   cp keystore.properties.example keystore.properties
   ```

   ```properties
   storeFile=/absolute/path/to/pixelsms-release.jks
   storePassword=...
   keyAlias=pixelsms
   keyPassword=...
   ```

2. Build:

   ```bash
   ./gradlew :app:assembleRelease
   ```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`.
`keystore.properties` and all keystores are git-ignored.

Signing can also be supplied through environment variables, which is what CI
uses:

```bash
export PIXELSMS_KEYSTORE_FILE=/path/to/pixelsms-release.jks
export PIXELSMS_STORE_PASSWORD=...
export PIXELSMS_KEY_ALIAS=pixelsms
export PIXELSMS_KEY_PASSWORD=...
```

If no signing material is present (for example on F-Droid's build server),
Gradle produces an **unsigned** release APK and F-Droid signs it.

---

## Releasing

Releases are automated with GitHub Actions.

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add a changelog entry under `fastlane/metadata/android/en-US/changelogs/`.
3. Commit, tag, and push:

   ```bash
   git commit -am "Release 1.0"
   git tag v1.0
   git push origin main --tags
   ```

The `Release` workflow builds and tests the project, signs the APK, writes a
SHA-256 checksum, and attaches both to a GitHub Release.

### Required GitHub Secrets

| Secret | Description |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | Base64-encoded release keystore (`.jks`) |
| `SIGNING_STORE_PASSWORD` | Keystore password |
| `SIGNING_KEY_ALIAS` | Key alias (for example `pixelsms`) |
| `SIGNING_KEY_PASSWORD` | Key password |

Generate the base64 value on macOS/Linux:

```bash
base64 -i pixelsms-release.jks | tr -d '\n' > keystore.base64
```

Keep the original keystore and passwords in a safe place. Losing the key means
existing users cannot receive updates signed by you.

`CI` runs unit tests and a debug build on every push and pull request.

---

## F-Droid

The repository ships everything F-Droid needs:

- `LICENSE` — GPL-3.0-or-later
- `fastlane/metadata/android/en-US/` — title, descriptions, changelog, icon,
  and screenshots
- `fdroid/com.meamank.pixelsms.yml` — build metadata template for the
  [fdroiddata](https://gitlab.com/fdroid/fdroiddata) repository
- A build that works without signing secrets
- Version information in the standard Gradle location, so F-Droid's update
  checker can read it

To request inclusion, open a merge request against
[fdroiddata](https://gitlab.com/fdroid/fdroiddata) adding
`metadata/com.meamank.pixelsms.yml` from `fdroid/`, or open an RFP issue in the
[submission queue](https://gitlab.com/fdroid/rfp/-/issues).

Each release must have a matching git tag (for example `v1.0`) because
`UpdateCheckMode: Tags` is used.

### Reproducible builds

Reproducible builds let F-Droid verify that its build matches the signed APK
published on GitHub. Pixel SMS has no native code, which makes this practical.
The goal is for `./gradlew :app:assembleRelease` to produce byte-identical
output when the same JDK, SDK, and Gradle versions are used. Contributions that
improve reproducibility are welcome.

---

## Permissions

Pixel SMS requests only what an SMS app needs. Nothing is sent anywhere.

| Permission | Why |
| --- | --- |
| `RECEIVE_SMS` | Receive text messages |
| `READ_SMS` | Show conversations and history |
| `SEND_SMS` | Send messages |
| `RECEIVE_MMS` | Receive multimedia messages |
| `READ_CONTACTS` | Show names and photos for senders (optional; can be declined) |
| `READ_PHONE_STATE` | List SIMs when you choose a SIM (optional) |
| `POST_NOTIFICATIONS` | New-message, OTP, reminder, and download notifications |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | Optional unlock for hidden Finance balances |

Notes:

- Contacts access is optional. You can deny it and still use SMS.
- SMS access is required to act as the default messaging app.
- There is no `INTERNET` permission.

---

## Data, backup and export

- Messages are read from and written to Android's system SMS/MMS provider; Pixel
  SMS also keeps a local index in a Room database for conversations and Finance.
- Attachments are cached in the app's private storage.
- Preferences are stored in app-private `SharedPreferences`.
- Android cloud backup excludes every Pixel SMS data domain.
- Device-to-device transfer is allowed on Android 12+ so you can migrate without
  a cloud account.
- To move messages between phones manually, use Android's system backup/transfer
  or export from your SMS provider; Pixel SMS does not upload anything.

Uninstalling the app removes its local index, preferences, and cached
attachments. Messages in the system SMS provider remain unless you delete them.

---

## Verify the privacy claims

You do not have to trust the README. Check the source and the built APK.

```bash
# 1. No internet permission in the manifest
grep -R "android.permission.INTERNET" app/src/main/AndroidManifest.xml
# (no output)

# 2. No network libraries in the dependency list
grep -RniE "okhttp|retrofit|firebase|play-services|analytics|crashlytics" \
  app/build.gradle.kts gradle/libs.versions.toml
# (no output)

# 3. Inspect a built APK
aapt2 dump permissions app/build/outputs/apk/release/app-release.apk
# android.permission.INTERNET should not be listed

# 4. Check for network-related strings in the source
grep -RniE "https?://|Socket|URLConnection" app/src/main/java \
  | grep -v "schemas.android.com\|apache.org\|local.invalid"
# only documentation, link detection and user-facing URL handling
```

The only `https://` strings in the code are used to *recognise* links in
messages (so they can be shown and confirmed), not to fetch anything.

---

## Project structure

```
app/src/main/java/com/meamank/pixelsms/
├── core/          # shared utilities (clipboard, formatting, …)
├── data/          # SMS/MMS repositories, Room, prefs, notifications
│   ├── contacts/
│   ├── db/
│   ├── finance/
│   ├── messages/
│   ├── mms/
│   ├── prefs/
│   └── sms/
├── di/            # small dependency container
├── domain/        # models and local parsers
│   ├── model/
│   └── parser/
├── mmslib/        # AOSP-derived MMS PDU codec (Apache-2.0)
└── ui/            # Compose UI
    ├── alerts/    # reminders
    ├── app/       # app shell and navigation
    ├── compose/   # external SENDTO entry point
    ├── finance/   # Finance dashboard
    ├── messages/  # inbox, conversation, message bubbles
    ├── onboarding/
    ├── settings/
    └── theme/

fastlane/metadata/android/en-US/   # F-Droid / Play-style listing
fdroid/                             # fdroiddata build metadata template
.github/workflows/                  # CI and release automation
docs/                               # design and implementation notes
```

---

## Contributing

Contributions are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) and
[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) first.

- Keep the app offline: do not add `INTERNET` or network dependencies.
- Keep user data on the device: no analytics, ads, or remote logging.
- Run `./gradlew :app:testDebugUnitTest` before opening a pull request.
- For UI changes, include a screenshot or screen recording.
- For security issues, follow [SECURITY.md](SECURITY.md) instead of opening a
  public issue.

---

## Security

SMS and MMS are not end-to-end encrypted. Pixel SMS does not claim to change
that. It does aim to keep local data private and to avoid unnecessary attack
surface: no network stack, no WebView, no exported components beyond what
Android requires for an SMS app.

To report a vulnerability, see [SECURITY.md](SECURITY.md).

---

## License

Pixel SMS is free software licensed under the
**GNU General Public License v3.0 or later**. See [LICENSE](LICENSE).

Third-party notices are in [NOTICE](NOTICE). Bank and payment brand logos are
trademarks of their respective owners and are used only to identify message
senders.
