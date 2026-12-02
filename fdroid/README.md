# F-Droid submission notes

The file in this directory is a template for
[fdroiddata](https://gitlab.com/fdroid/fdroiddata), the repository that builds
and publishes apps for F-Droid.

## Before submitting

1. **Publish the source on GitHub.** The repository must be public at
   <https://github.com/meamank/pixelsms>.
2. **Tag the release.** `versionCode 1` / `versionName 1.0` must have a matching
   `v1.0` tag on the commit F-Droid will build.
3. **Keep the Fastlane listing up to date** in
   `fastlane/metadata/android/en-US/`.
4. **Confirm the license** is present in `LICENSE` (GPL-3.0-or-later).
5. **Confirm the build works without signing material.** On a machine with no
   `keystore.properties`, run:

   ```bash
   ./gradlew :app:assembleRelease
   ```

   The output should be an *unsigned* APK. F-Droid signs it with its own key.

## Submit

Create a **new branch** in your fork. Do not commit to `master`: F-Droid asks
contributors not to open merge requests from a protected branch.

```bash
# Fork https://gitlab.com/fdroid/fdroiddata and clone your fork
cd fdroiddata
git checkout -b com.meamank.pixelsms
cp /path/to/pixelsms/fdroid/com.meamank.pixelsms.yml metadata/com.meamank.pixelsms.yml
fdroid readmeta
fdroid rewritemeta com.meamank.pixelsms
fdroid lint com.meamank.pixelsms
fdroid checkupdates --allow-dirty com.meamank.pixelsms
fdroid build com.meamank.pixelsms
```

Then commit, push, and open a merge request with the **New App** label. You can
also open an RFP issue first:
<https://gitlab.com/fdroid/rfp/-/issues>.

### If the pipeline fails immediately with no jobs

A brand-new GitLab account must verify its identity before GitLab.com shared
runners are allowed to run CI jobs. The symptom is a pipeline that fails in
under a second with `started_at: null`, `duration: null`, and zero jobs.

Verify the account with a phone number or credit card at
<https://gitlab.com/-/profile/account>, then retry the pipeline. If verification
is not possible, say so in the merge request and ask a maintainer to run CI.

Also make sure:

- the fork is public,
- the merge request comes from a topic branch, not `master`,
- the `commit:` field is the **full 40-character hash**, not a tag or branch.

## Update the metadata for each release

- Add a `Builds` entry with the new `versionName`, `versionCode`, and tag.
- Update `CurrentVersion` and `CurrentVersionCode`.
- Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.

`UpdateCheckMode: Tags` lets F-Droid discover new `v*` tags automatically.

## Build environment

Pixel SMS currently targets API 37 and uses AGP 9.4.1. The F-Droid build server
must have the `platforms;android-37.0` and `build-tools;36.1.0` packages
available. If the build server lags behind, either wait for an update or adjust
`compileSdk`/`targetSdk` after testing.

## Install-time signature

F-Droid signs its APKs with the F-Droid key. GitHub releases are signed with the
project release key. Android will not upgrade between the two, so users must
choose one source or uninstall/reinstall when switching.

## Reproducible builds

Pixel SMS has no native code, which makes reproducible builds feasible. If you
want F-Droid to verify GitHub releases:

1. Build the same tag locally with the same JDK, SDK, and Gradle versions.
2. Follow the [reproducible builds guide](https://f-droid.org/docs/Reproducible_Builds/).
3. Add the `Binaries` and `AllowedAPKSigningKeys` entries to the fdroiddata
   metadata, pointing at the GitHub release APK and the release certificate.

The release certificate SHA-256 fingerprint is printed by:

```bash
apksigner verify --print-certs PixelSMS-v1.0.apk
```
