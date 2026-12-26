# Validation

Automated checks:

- Java compilation against Android API 29 and APK signature verification (v2/v3).
- ADB protocol vectors: valid payload, checksum/magic corruption, invalid length, truncation and wire encoding.
- Resolution transaction tests with a simulated property service: successful writes, verification failure, partial failure rollback and restoration of empty/non-square originals.
- UI behavior tests: English default and Russian switching/persistence, installed game versions, search, profiles, invalid resolution rejection, apply without launching, explicit launch, confirmation cancellation, untested firmware consent, configured versus reported refresh rate formatting, and buffer measurement.

Earlier device validation on PICO 4 A8110 firmware 5.9.9 established that the Beat Saber OVR port honored a base of 1920: recommended and created buffer 1920×1920, menu buffer 2304×2304 with the game's 1.2 multiplier. This is not a measurement of per-frame rendering scale or FPS.

Other firmware versions, other game runtimes, and root-ADB availability after reboot require separate device validation. A successful getprop verification alone does not prove a game's rendered dimensions. Installation and UI smoke checks do not restart games or change resolution profiles.
