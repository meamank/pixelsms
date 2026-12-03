# IzzyOnDroid inclusion request

Copy the body below into a new issue at
<https://codeberg.org/IzzyOnDroid/repodata/issues/new>.

Title:

```text
[AppRequest] Pixel SMS
```

You need a Codeberg account. Their policy summary is at
<https://izzyondroid.org/docs/general/AppInclusionPolicy/>.

**Fill in the "Assistance Level" section yourself.** IzzyOnDroid asks every
submitter to declare how much of the code was generated with AI tools, and a
`needs/llm-check` label is applied to every request. Do not guess or leave it
blank — answer it accurately.

---

### Guidelines

- [x] I am the developer of the app.
- [x] The app complies with the [App Inclusion Policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/).
- [x] The app is not already listed in the repo or issue tracker.
- [x] The [Fastlane](https://izzyondroid.org/docs/general/Fastlane/) folder is available in the app's repo.

### Link to the source code

https://github.com/meamank/pixelsms

### Link to app in another app store

https://github.com/meamank/pixelsms/releases

### License used

GPL-3.0-or-later

### Categories

Phone & SMS

### Summary

Private, offline-first SMS and MMS messenger. No internet permission, no accounts, no analytics.

### Description

Pixel SMS is a Material 3 SMS/MMS messenger built for people who want their
messages to stay on their phone.

The release APK does not request the `INTERNET` permission at all, so it cannot
send anything anywhere. There is no account, no sync, no analytics, no crash
reporting, no ads, and no Google Play Services. Everything runs on the device:

- Multi-SIM SMS and MMS, group threads, delivery reports, dual-SIM selection
- On-device OTP detection with a one-tap copy action on the notification
- Message reminders
- On-device parsing of bank and payment SMS to show transactions
- Search, pinning, archiving, per-conversation themes, Material You colors
- Link confirmation before opening any URL found in a message

The UI is available in English; the app targets Android 7.0 and newer.

### Build instructions

```bash
git clone https://github.com/meamank/pixelsms.git
cd pixelsms
./gradlew assembleRelease
```

Without a `keystore.properties` file this produces an **unsigned** release APK.
The signed APK published on GitHub is built by the repository's release
workflow from the same source.

### Assistance Level

<!-- Pick one: None / Minor / Moderate / Dominant, then delete this comment -->

### "AI" Tool(s)

<!-- Complete honestly, or write "N/A" -->

### What did the tools help with, and how?

<!-- Complete honestly, or write "N/A" -->

### AI Accountability

- [ ] The human developer(s) reviewed and edited all "AI"-generated outputs
- [ ] The human developer(s) ran manual tests and manually verified all changes

### Further Notices

- Application ID: `com.meamank.pixelsms`
- Source code: <https://github.com/meamank/pixelsms>
- License: GPL-3.0-or-later (`LICENSE`), third-party notices in `NOTICE`
- Releases / APK: <https://github.com/meamank/pixelsms/releases>
- Fastlane metadata: `fastlane/metadata/android/en-US/` (title, short and full
  description, icon, screenshots, changelog)
- Release APK is signed with the project key `CN=Pixel SMS, O=meamank, C=IN`,
  SHA-256 `CB:BA:58:9E:1C:EC:93:12:59:A6:D5:8A:99:96:46:CA:62:8D:02:6F:20:84:CD:0B:BB:A1:20:F7:BB:CA:9E:82`
- APK size: about 5.4 MB
- No `INTERNET` permission, no trackers, no analytics SDKs, no proprietary
  dependencies
- An earlier F-Droid submission was closed pending the three-month track-record
  policy (<https://gitlab.com/fdroid/fdroiddata/-/merge_requests/60214>); the
  build itself passed every pipeline job, including `fdroid build` and
  `check apk`
