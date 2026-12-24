# PICO Tuner

[Русский](README.md) · **English**

PICO Tuner manages the base rendering resolution on PICO 4. It includes a headset
APK and desktop applications with a local browser interface for Windows and Linux.
Profiles are stored on the headset and shared by all versions of the application.

## Downloads

Ready-to-run files are available in [GitHub Releases](https://github.com/VLPLAY-Games/pico4-resolution-tuner/releases):

- `PICO-Tuner.apk` — headset application;
- `PICO-Tuner-Windows-x64.zip` — Windows 10/11 x64, including Python runtime and ADB;
- `PICO-Tuner-Linux-x64.zip` — Linux x86_64 with glibc 2.35+, including Python runtime and ADB;
- `SHA256SUMS.txt` — file checksums.

The packaged desktop applications do not require a separate Python or ADB installation.
Version `1.0.0-beta` is a prerelease.

## Compatibility

- PICO 4, model A8110, PICO OS 5.9.9 / Android 10.
- An existing root-ADB configuration is required.
- Standalone headset operation requires local ADB at `127.0.0.1:5555`.
- A compatibility check blocks other models and firmware versions.

The application discovers installed apps with a launchable activity. System apps
are hidden by default and can be shown with a toggle.

## Headset application

1. Install `PICO-Tuner.apk` using the desktop interface or:

   ```bash
   adb install --no-incremental -r PICO-Tuner.apk
   ```

2. Open PICO Tuner in the headset application library.
3. Select an application and a base resolution per eye.
4. Choose “Применить и запустить” (Apply and launch).

“Сохранить профиль” (Save profile) saves settings without restarting the game.
Apply and launch closes the selected application, applies its profile and starts
it again. Save game progress before restarting an application.

After the game loads, “Проверить буфер игры” (Check game buffer) reads the latest
created Eye Buffer size from the process logs. Missing measurements are reported
explicitly; system property values are not presented as measured resolution.

## Windows and Linux

Extract the entire archive, keeping `platform-tools` and all other files intact.

- **Windows:** run `PICO-Tuner.exe`.
- **Linux:** run `./PICO-Tuner` from a terminal. If required, run
  `chmod +x PICO-Tuner platform-tools/adb` first.

The interface opens in a browser at a local `127.0.0.1` address. Normal operation
does not require internet access. Closing the terminal or pressing `Ctrl+C` stops
the local server.

Connect the headset over USB with debugging authorized. “Установить на шлем”
(Install on headset) installs the included APK. “Активировать ADB” (Activate ADB)
checks root access and enables TCP-ADB on port 5555; it does not obtain root.
Use `--serial DEVICE_SERIAL` when multiple devices are connected, or
`--adb /path/to/adb` to select an ADB executable.

## Built-in profiles

| Application | Base resolution per eye |
|---|---|
| Beat Saber | 1920×1920 |
| Walkabout Mini Golf | 1920×1920 |
| Budget Cuts Ultimate | 1800×1800 |
| FNaF: Help Wanted | 1728×1728 |
| Moss | 1680×1680 |
| Moss: Book II | 1650×1650 |

Custom profiles can be saved for other applications. The accepted input range
is 1024–3072 pixels per dimension.

## Profile behavior and restoration

Resolution settings are global. Profiles are applied when launching through
PICO Tuner. Launching from another library retains the last applied values.

Base resolution is not a hard limit for every game texture. Games may apply an
internal scale, dynamic resolution or a separate menu multiplier. For example,
a 1920×1920 base buffer with a 1.2 menu multiplier produces 2304×2304.
Log-based checks report the created buffer size, not continuous internal render
viewport measurements or frame rate.

Original values are saved on first connection. “Восстановить исходное разрешение”
(Restore original resolution) restores the saved values without deleting profiles.
This restores a previous configuration rather than factory defaults.

OVR-port overrides are temporary and reset after a reboot. If local root-ADB is
unavailable after rebooting, activation from a PC is required again.

## Scope of changes

Only four PICO and OVR-port resolution properties are modified. CPU/GPU levels,
FFR, display refresh rate and thermal protection remain unchanged. Previous values
are restored if applying a profile fails. The application does not modify system
partitions, mounts, the bootloader, firmware or system startup configuration.

Details: [change boundaries and data storage](docs/SAFETY.md).

## Running from source

Python 3.10+ and ADB are required. ADB can be in `PATH` or in `platform-tools`
beside the application. On Windows, `start-windows.bat` downloads portable Python
and ADB from their official sites on first use. On Linux, run `./start-linux.sh`.

```bash
python3 pico_tuner.py --version
python3 pico_tuner.py status
python3 pico_tuner.py measure com.beatgames.beatsaber
python3 pico_tuner.py save com.polyarc.MossGame 1680
python3 pico_tuner.py launch com.polyarc.MossGame 1680
python3 pico_tuner.py restore
```

A resolution value of `0` applies the saved original settings.

## Building and publishing

GitHub Actions runs tests and builds the APK, Windows EXE and Linux executable.
Pushes to `main` produce CI artifacts. Tags such as `v1.0.0-beta` additionally
publish all packages and checksums to GitHub Releases. Tags with a suffix are
published as prereleases. A release becomes available after every asset has been
uploaded. A permanent APK signing key is stored in Actions Secrets.

Details: [build instructions](docs/BUILDING.md).
