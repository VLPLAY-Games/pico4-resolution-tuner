# Building the headset APK

The app uses Java 8 source syntax, JDK 17, Android API 29, Build Tools 34.0.0, and no third-party runtime dependencies. Node.js is used only for UI tests. Android resources include a vector launcher icon.

Set the local tool paths, then build:

```sh
export PICO_JAVA_HOME=/path/to/jdk-17
export PICO_BUILD_TOOLS=/path/to/android-sdk/build-tools/34.0.0
export PICO_ANDROID_JAR=/path/to/android-sdk/platforms/android-29/android.jar
./build.sh
node tests/test-ui.cjs
PATH="$PICO_JAVA_HOME/bin:$PATH" ./tests/run-java-tests.sh
```

The local defaults point to ignored tools under `tools/`. `build.sh` creates a local signing key if none exists; keep `tools/signing.p12` private and backed up. Updates must use the original key. The output is `dist/PICO-Tuner.apk`, verified with apksigner. Build output is cleaned before compilation to avoid stale classes.

Install with `adb install --no-incremental -r dist/PICO-Tuner.apk`. Installation does not configure root or ADB.

## CI and release automation

`.github/workflows/build.yml` tests the UI, builds the APK, verifies signing, runs ADB protocol tests and resolution transaction tests, and uploads `PICO-Tuner-APK`. No desktop applications are built. `tests/device/` contains a separate same-signature instrumentation runner for opt-in device checks; it is not included in the production APK. Use only on an explicitly authorized headset and remove the test package afterward.

CI requires the repository secret `ANDROID_KEYSTORE_BASE64`, containing the existing PKCS12 signing key as base64. The current local build key uses the build password configured in `build.sh`; do not commit the key itself. Replacing the key prevents in-place updates.

To publish a version:

1. Update `VERSION`, `AndroidManifest.xml` (increment versionCode), the UI version, and `docs/releases/<version>.md`.
2. Commit the reviewed changes and push the branch.
3. Create and push a matching annotated tag `v<version>`.

The release job requires a tag matching `VERSION`, downloads the signed APK, computes `SHA256SUMS.txt`, creates a draft with both assets, and publishes it after the upload. A version containing a hyphen is marked as a prerelease. A retry leaves an already published release unchanged. Historical tags are not rebuilt or rewritten.
