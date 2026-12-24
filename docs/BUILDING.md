# Building PICO Tuner

## Requirements

- Python 3.10+ and Node.js 20+ for tests.
- JDK 17, Android Build Tools 34.0.0 and Android API 29 for the APK.
- PyInstaller dependencies from `requirements-build.txt` for desktop packages.
- A permanent `tools/signing.p12` key for compatible APK updates.

`VERSION`, the Android manifest and the interface header use the same release version.
Android `versionCode` must increase for every installed update.

## APK

```bash
export PICO_JAVA_HOME=/path/to/jdk-17
export PICO_BUILD_TOOLS=/path/to/android-sdk/build-tools/34.0.0
export PICO_ANDROID_JAR=/path/to/android-sdk/platforms/android-29/android.jar
./build.sh
```

Without overrides, `build.sh` uses the local SDK/JDK under `tools`.
The output is `dist/PICO-Tuner.apk`. A local signing key is created on first build.
Keep the key outside Git. Its local store password is `pico-local-build`.

## Desktop

Build on the target operating system, with the APK already in `dist`:

```bash
python -m pip install -r requirements-build.txt
python -m PyInstaller --noconfirm PICO-Tuner.spec
python scripts/package_desktop.py --platform linux
python scripts/smoke_desktop.py
```

Use `--platform windows` on Windows. Packaging downloads official Android Platform
Tools and includes both README languages, the APK and the version file.
The smoke check verifies the packaged executable, embedded version and bundled ADB.

## CI and releases

The `ANDROID_KEYSTORE_BASE64` repository secret must contain a base64-encoded copy
of `tools/signing.p12`. Builds stop if the secret is absent so APK updates always
use the same signing identity. The signing key is never uploaded as an artifact.

- A push to `main` runs tests and builds APK, Windows and Linux artifacts.
- A version tag such as `v1.0.0-beta` also publishes a GitHub Release.
- Release assets include the APK, both desktop archives and `SHA256SUMS.txt`.
- Releases are initially created as drafts and published after all assets upload.
- Versions containing a hyphen are marked as prereleases.
- A published release is never silently replaced by a rerun.

To publish a new version, update `VERSION`, Android `versionName`/`versionCode`,
the interface header and `docs/releases/VERSION.md`; commit and push the changes,
then push a matching `vVERSION` tag. The release job has `contents: write` access;
other jobs keep read-only repository permissions.

## Tests

```bash
python -m unittest discover -s tests -v
node tests/test-ui.cjs
```

`build.sh` verifies APK signatures. CI also runs the Java ADB protocol checks and
smoke checks the packaged desktop executables. Device tests and rendering behavior
are described in [TESTING.md](TESTING.md).
