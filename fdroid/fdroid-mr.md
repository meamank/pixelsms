# F-Droid resubmission draft

The first submission (MR !60214) was closed on 2026-12-03 for three reasons:

1. the merge request template was not followed,
2. the app had not been developed for three months yet,
3. the reviewer judged that it does not offer unique features.

This file is the merge request description to use when resubmitting. Replace
`vX.Y` placeholders once the next release is tagged.

The three-month mark from the start of development (2026-10-23, the date of the
oldest source files) is around **2027-01-23**. The public git history only
starts on 2026-12-02, so keep committing regularly until then — the reviewer
looks at the repository, not at file timestamps.

Submit with:

```bash
cd ~/fdroiddata-fork
git checkout -b com.meamank.pixelsms-resubmit
cp /path/to/pixelsms/fdroid/com.meamank.pixelsms.yml metadata/com.meamank.pixelsms.yml
# update commit: to the new release commit, then
git commit -am "New app: Pixel SMS"
git push origin com.meamank.pixelsms-resubmit
```

Then open the merge request with the title `New app: Pixel SMS`, paste the
description below, and apply the `New App` label.

---

## Abstract for new app inclusion

### Please introduce the functions and usage of your app in summary, and also attach some screenshots.

Pixel SMS is a Material 3 SMS/MMS messenger for Android 7.0 and newer.

It sends and receives SMS and MMS, groups them into conversation threads,
supports multi-SIM devices and delivery reports, and adds a few conveniences
that all run locally:

- OTP detection: codes are recognised on-device and offered with a copy action
  on the notification.
- Message reminders.
- On-device parsing of bank and payment SMS into a transaction list.
- Full-text search, pinning, archiving, per-conversation themes, Material You
  colours.
- A confirmation sheet before opening any link found in a message.

Screenshots: `fastlane/metadata/android/en-US/images/phoneScreenshots/`
(three screenshots, also attached to this merge request).

### Please elaborate why you wrote this app. Please highlight the unique functions it provides over other similar apps in F-Droid.

I wanted an SMS app that provably cannot send my messages anywhere. Most
messengers in this repository are excellent, but they still request network
access for optional features, crash reporting, or RCS-related work.

Pixel SMS is built around a hard constraint: **the release APK does not request
the `INTERNET` permission.** That is not a setting or a build flavour — the
manifest has no network permission, so the app cannot exfiltrate messages even
if it wanted to. You can verify it without trusting me:

```bash
aapt2 dump badging PixelSMS-vX.Y.apk | grep uses-permission
```

What it adds on top of the messaging basics:

- **No network permission at all**, plus no accounts, analytics, ads, crash
  reporting, cloud sync, or Google Play Services.
- **On-device OTP handling** with a copy action directly on the notification.
- **Bank/payment SMS parsing** into a local transaction view, including ligature
  and amount normalisation for Indian bank formats, with MIT-licensed logos.
- **Link confirmation** before a URL is opened, so a smished link never opens
  by accident.
- **Message reminders** for messages you need to act on later.

The source, the Fastlane listing, and every release APK are public.

## Checklist

### Policy

- [x] The app complies with the [inclusion policy](https://f-droid.org/docs/Inclusion_Policy).
  The app has been under active development since 2026-10-23.
- [x] The original app author has been notified. I am the author.
- [x] The upstream app source code repo contains the app metadata in a
  [Fastlane](https://gitlab.com/snippets/1895688) structure, including the
  `en-US` locale, summary, description, icon, screenshots and changelogs.

### Docs

- [x] I have read the [guide](https://gitlab.com/fdroid/fdroiddata/-/blob/master/CONTRIBUTING.md).
- [x] The metadata follows the [templates](https://gitlab.com/fdroid/fdroiddata/tree/master/templates).
- [x] I have read the [Build Metadata Reference](https://f-droid.org/docs/Build_Metadata_Reference/).
- [x] I have read the [Quick Start Guide](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/).

### Merge Request Setup

- [x] The title follows the "New app: app name" format.
- [x] The fork is public and the branch is not protected.
- [x] No rebase was performed beyond what was needed.
- [x] No fdroiddata or RFP issue is related to this app.
- [x] Only one app is submitted in this merge request.

### Metadata

- [x] Metadata is in `metadata/com.meamank.pixelsms.yml`.
- [x] Metadata is valid YAML with LF line endings.
- [x] No descriptions, changelogs or images are duplicated in the metadata; they
  live in the upstream Fastlane folder.
- [x] Releases are tagged (`v*`) and `AutoUpdateMode: Version` /
  `UpdateCheckMode: Tags` are enabled.
- [x] The issue tracker and contact information are in the metadata and README.
- [x] `AuthorName` is set.
- [x] No external repositories are used, so no submodules are needed.
- [ ] Reproducible builds are not enabled yet. The project has no native code,
  so this is planned; the GitHub release APK and the F-Droid build would then
  share the developer signature. Until then F-Droid signs with its own key.
- [x] ABI splits are not needed; the APK is about 5.4 MB.
- [x] Only the latest version is listed.
- [x] No disabled versions are listed.
- [x] The `commit` field is the full 40-character hash.

### Pipeline

- [x] All pipelines pass.
- [x] All warnings and errors in the Reports tab are fixed or explained.
- [x] The CI runners ran without needing identity verification.

/label ~"New App"
