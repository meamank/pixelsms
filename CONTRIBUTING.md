# Contributing to Pixel SMS

Thanks for helping build a private, offline SMS app.

## Ground rules

1. **Stay offline.** Do not add `android.permission.INTERNET`, network libraries,
   remote configuration, or telemetry. This is a hard requirement, not a
   preference.
2. **Keep data on device.** No analytics, ads, crash reporting, cloud sync, or
   remote logging.
3. **Respect the GPL.** Contributions are accepted under
   GPL-3.0-or-later, the project's license.
4. **Be kind.** Follow [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## Getting started

```bash
git clone https://github.com/meamank/pixelsms.git
cd pixelsms
./gradlew :app:assembleDebug
```

Requirements: JDK 17+ (JDK 21 recommended) and Android SDK API 37.

## Before you open a pull request

- Run unit tests:

  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

- Build both variants:

  ```bash
  ./gradlew :app:assembleDebug :app:assembleRelease
  ```

- If you changed UI, attach a screenshot or short screen recording.
- If you changed string resources, keep them in `app/src/main/res/values/strings.xml`.
- If you changed Room entities, commit the generated schema under `app/schemas/`.
- Avoid committing generated build output, APKs, keystores, or IDE files.

## Code style

- Kotlin, 4-space indentation, official Kotlin style.
- Jetpack Compose UI; keep screens consistent with the existing Material 3
  components.
- Prefer small, focused changes over broad rewrites.
- Keep comments about *why*, not *what*.

## Commit messages

Use a short imperative subject and, when useful, a body explaining the reason.

```
Add per-conversation mute

Muted senders no longer post notifications. The setting is stored in
MutedSenderStore and exposed from the conversation overflow menu.
```

## Translation

English strings live in `app/src/main/res/values/strings.xml`. Translations can
be added under `app/src/main/res/values-<locale>/strings.xml`. Please keep
format specifiers and HTML entities intact.

## F-Droid and release changes

If a change affects packaging, permissions, the application ID, or the build
requirements, update:

- `README.md`
- `fdroid/com.meamank.pixelsms.yml`
- `fastlane/metadata/android/en-US/full_description.txt` (if user-visible)

## Reporting bugs

Use the issue templates. For security issues, follow [SECURITY.md](SECURITY.md).
