# NotiGlass signing conflict — root cause and fix

## Evidence
- v1.1.0 APK (`~/workspace/your_files/NotiGlass-v1.1.0.apk`, same size as GitHub release asset) signer cert SHA-256:
  `114d8998c41956e8417caa31f6f545c164430f8678b1effbab040b0040743418`
- v2.0.0 release APK signer cert SHA-256:
  `3c1a11ab3d3f0ea76a22b368217028600489dfc358be31af60458781882561e7`
- Timeline (GitHub API): v1.1.0 release published 2026-12-12T04:34:20Z;
  `keystore/release.jks` first committed 2026-12-12T04:55:48Z (a6443cea42),
  i.e. AFTER v1.1.0 was built/released.
- v2.0.0 workflow preserves `keystore/` + `.github/scripts/apply-fixed-signing.py`
  during source import and patches `app/build.gradle.kts` to sign debug+release
  with `../keystore/release.jks` alias `release`. So v2.0.0 is correctly signed
  with the fixed keystore; v1.1.0 was signed with the ephemeral CI runner key
  (default debug key generated on that runner), whose private key no longer exists.
- No local `.jks`/`.keystore` copy of the old key exists in the workspace.

## Conclusion
Updating in place over the currently installed v1.1.0 (or any pre-fixed-keystore
build) is impossible: Android requires the same signing certificate, and the old
private key is lost. One-time uninstall of the old app, then install v2.0.0.
From v2.0.0 onward, all builds signed with the committed fixed keystore will
update in place, as long as the keystore is never replaced.

## Changes to make (repo)
1. `.github/workflows/build-apk.yml` verify step: after `apksigner verify`,
   assert signer cert SHA-256 equals
   `3c1a11ab3d3f0ea76a22b368217028600489dfc358be31af60458781882561e7`
   and fail the build otherwise. This prevents ever shipping a differently
   signed APK again.
2. Release notes: remove the false claim that v2.0.0 upgrades over earlier
   builds; state one-time uninstall needed for v1.1.0 and earlier, upgrades
   work from v2.0.0 onward.
3. Security: workflow currently passes the keystore password in plaintext on
   the command line; move it to a GitHub Actions secret. (Keystore itself is
   committed in the repo, so treat the key as public: fine for sideloading,
   but for Google Play use a separate upload key kept private.)
4. Never regenerate/replace `keystore/release.jks`; back it up outside GitHub.
5. F-Droid builds will be signed with F-Droid's key, so they also cannot
   update over the GitHub build (and vice versa) — expected, document it.
