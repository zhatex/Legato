# Releasing Legato

This is the checklist for a stable or beta release. The updater in the app reads the GitHub
Releases API of `zhatex/Myspot` and installs the APK named `Legato-<version>-ARMv8.apk` (64-bit
phones) or `Legato-<version>-ARMv7.apk` (32-bit phones), matching GitHub's `sha256:` asset digest
before installing. A release that does not follow these names and digests will only open its page
in the updater instead of installing.

## 1. Prepare the version

1. Set the version name and code in `base/app/build.gradle.kts` and `base/wear/build.gradle.kts`
   (defaults `val version` and `val versionCode`; the next release after 1.0.7 is `1.0.8` / `208`).
2. Add the release section to `CHANGELOG.md`:

   ```markdown
   ## 1.0.8

   - What changed, in plain words.
   ```

   The GitHub release notes are taken from this section (the tag-only CI job also does this).
3. Update the version in the README build example if needed, and commit the preparation as one
   small commit on `main`.

## 2. Test and check the repository

```bash
cd base
./gradlew :app:testDebugUnitTest :extensions:test :pass:test :catalog:test
```

The CI workflow (`.github/workflows/android.yml`) also runs the repository hygiene check: no
`*.jks`, `*.keystore`, `*.p12`, `*.pfx` or `keystore.properties` may be tracked, and the old
`kota-zo/myspoti-*` URLs or old OAuth client ID must not come back in main sources. Never commit a
signing key or its passwords; the release signing files stay outside the repository.

## 3. Build and verify the APKs

Build with your own key (export `MYSPOTI_KEYSTORE`, `MYSPOTI_KEYSTORE_PASSWORD`, `MYSPOTI_KEY_ALIAS`,
`MYSPOTI_KEY_PASSWORD`, and `MYSPOTI_UPDATE_REPO=zhatex/Myspot`):

```bash
cd base
./gradlew assembleRelease :app:collectApks \
  "-PappVersionName=1.0.8" "-PappVersionCode=208" "-PupdateRepo=zhatex/Myspot"
```

The four APKs land in `base/app/build/release-apks/`:

- `Legato-<version>-ARMv8.apk` — 64-bit phones
- `Legato-<version>-ARMv7.apk` — 32-bit phones
- `Legato-<version>-universal.apk` — either architecture
- `Legato-<version>-TV.apk` — Android TV

Betas are named `Legato-Beta-<version>-...` and tagged `vX.Y.Z-beta.N`. Verify the package id is
`io.github.zhatex.legato`, the version name/code match, and the APKs are signed with the release
certificate (the certificate used through 1.0.7 has SHA-256
`38726030f01576c3b96926a04516a405172e8cc83c6a854e572270402ae31c44`):

```bash
apksigner verify --print-certs app-arm64-v8a-release.apk
aapt2 dump badging app-arm64-v8a-release.apk | grep -E "package:|version"
sha256sum Legato-1.0.8-*.apk
```

## 4. Tag and publish

```bash
git tag v1.0.8
git push origin main v1.0.8
```

Publish the release with the four APKs and notes (the 1.0.7 release was published this way):

```bash
gh release create v1.0.8 --repo zhatex/Myspot --title "Legato 1.0.8" --notes-file RELEASE_NOTES_v1.0.8.md
gh release upload v1.0.8 --repo zhatex/Myspot Legato-1.0.8-ARMv8.apk
gh release upload v1.0.8 --repo zhatex/Myspot Legato-1.0.8-ARMv7.apk
gh release upload v1.0.8 --repo zhatex/Myspot Legato-1.0.8-universal.apk
gh release upload v1.0.8 --repo zhatex/Myspot Legato-1.0.8-TV.apk
```

The workflow's `release` job is tag-triggered and can build with repository secrets instead; do not
run both for the same tag. If publishing by hand, re-run `gh release upload --clobber` if an upload
was interrupted, then check the assets are all attached.

## 5. Verify the updater will find it

After the release is published:

```bash
python3 tools/check_release.py v1.0.8 --apk-dir base/app/build/release-apks
```

This checks strict semver, draft/prerelease state, all four APK names, GitHub's `sha256:` digests
and the download URLs; with `--apk-dir` it also compares the built files' SHA-256 values (the same
check `AppUpdater` runs before installing). It calls `gh api repos/zhatex/Myspot/releases/tags/<tag>`,
the same REST API the app reads.

To run the offline check against the checked-in 1.0.7 payload (used in CI):

```bash
python3 tools/check_release.py --api-json base/app/src/test/resources/github-release-v1.0.7.json
```

The unit test `UpdateCheckerTest.parsesTheRealGitHubApiReleasePayload` also parses that payload with
the updater's own code, so a change in the updater's expectations is caught on every CI run.
