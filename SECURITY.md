# Security policy

## Supported versions

Pixel SMS is pre-1.0. Security fixes are applied to the latest release and the
`main` branch.

## Reporting a vulnerability

Please **do not** open a public issue for a security problem.

Use GitHub's private vulnerability reporting:

<https://github.com/meamank/pixelsms/security/advisories/new>

Include:

- A description of the issue and its impact.
- Steps to reproduce, or a proof of concept.
- The app version, Android version, and device/emulator details.
- Whether the issue requires a malicious app, a malicious message, physical
  access, or root.

You can expect an acknowledgement within a few days. Please give reasonable
time for a fix before public disclosure.

## Scope

In scope:

- The Android app and its local data handling.
- MMS/SMS parsing, attachment handling, and notification actions.
- The release build and signing configuration.
- Privacy claims, such as accidental network access or data collection.

Out of scope:

- Vulnerabilities in Android itself or in your mobile carrier's SMS/MMS network.
- SMS/MMS not being end-to-end encrypted (this is a property of the protocol).
- Issues that require root, a compromised device, or physical access to an
  unlocked phone.
- Social engineering.

## Design notes

- Pixel SMS does not request the `INTERNET` permission.
- Notification actions that copy an OTP run in a separate, transparent,
  recents-excluded task so they do not bring the app to the foreground.
- External links, email addresses, and phone numbers require confirmation before
  being handed to another app.
- Release keystores and signing passwords must never be committed. See
  [README.md](README.md#releasing).
