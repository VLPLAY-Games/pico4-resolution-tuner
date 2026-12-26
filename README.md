# PICO Tuner

[Русский](README.ru.md) · [Releases](https://github.com/VLPLAY-Games/pico4-resolution-tuner/releases)

A native PICO 4 application for managing base rendering resolution profiles for installed games. English is the default interface language; Russian is available in the header. The language choice is saved on the headset.

## Installation

Download **PICO-Tuner.apk** from Releases or a successful APK workflow run and install it with an Android APK installer or ADB:

```sh
adb install --no-incremental -r PICO-Tuner.apk
```

Open PICO Tuner from the headset's applications. Updates signed with the same key preserve existing profiles. There is no desktop application.

## Requirements

- PICO 4, model A8110; Android 8 or newer.
- An existing local ADB connection on `127.0.0.1:5555` with root access.
- Tested firmware: **5.9.9**. Other PICO 4 firmware versions can be used after acknowledging a warning before changing graphics settings. Compatibility is not guaranteed; root and property verification are still required.

PICO Tuner does not obtain root, configure ADB, or bypass ADB authentication. Connection errors indicate that the existing headset configuration must be checked.

## Usage

1. Select an installed game. Its installed version appears separately next to its name.
2. Choose a base resolution per eye, or the original values. **Save profile** only stores the choice.
3. Select **Apply without launching**, then open the game normally from the PICO library or file manager. A game that is already running may require a restart.
4. Alternatively, **Apply & launch** closes the selected game, applies its profile, and launches it. Save progress before confirming.
5. Use **Check game buffer** after loading the game to read the latest buffer size available in its logs.

Resolution properties are **global**. With automatic mode off, starting a game outside PICO Tuner uses the last applied settings. Enable **Automatic profiles for normal launches** to apply saved profiles before a fully closed game starts. A running session is left unchanged. See [automatic mode](docs/AUTO_MODE.md). Automatic mode must be re-enabled after a headset reboot. Temporary OVR properties also reset after reboot.

Built-in profiles: Beat Saber 1920, Walkabout Mini Golf 1920, Budget Cuts Ultimate 1800, FNaF: Help Wanted 1728, Moss 1680, Moss: Book II 1650. Any installed launchable application can have a custom profile from 1024 to 3072. System applications are hidden by default.

These are base Eye Buffer dimensions, not a hard upper limit. Game and menu multipliers can change the created buffer. On the tested Beat Saber OVR port, a base of 1920 produced a 1920×1920 buffer and a 2304×2304 menu buffer with its 1.2 multiplier. Other games require separate verification.

## Refresh rate and FPS

The interface shows the **configured refresh rate** and the **system-reported refresh rate** separately, with readable numbers such as `90 Hz` and `72 Hz`. These are not a game's FPS. The reported rate can differ from the configured value, including while the headset is asleep. Game FPS is not measured, and refresh rate settings are not changed.

## Safety and restoration

The app writes only four resolution properties, verifies them, and attempts to restore the previous values on an application or launch failure. **Restore original resolution** restores values captured on first use, including empty OVR values; it does not reset the headset to factory defaults. Existing profiles are retained.

No mounting, unmounting, remounting, flashing, bootloader changes, system partition edits, thermal changes, CPU/GPU changes, or FFR changes are performed. See [safety details](docs/SAFETY.md). Automatic mode and its separately confirmed one-time startup retry are opt-in; either can be switched off.

## Development

Java classes separate UI, ADB transport, checked shell operations, profiles, app catalog, resolution transactions, and buffer measurements. The bilingual WebView interface is in `assets/index.html`.

See [building and APK release automation](docs/BUILDING.md) and [validation](docs/TESTING.md). CI builds only the signed headset APK. Version tags publish the APK and its SHA-256 checksum to Releases.

## License

[Apache License 2.0](LICENSE).
