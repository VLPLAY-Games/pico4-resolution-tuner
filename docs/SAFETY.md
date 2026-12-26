# Safety boundaries

PICO Tuner supports PICO 4 model A8110. Firmware 5.9.9 has been tested; other firmware requires a warning acknowledgement before applying or restoring graphics settings. A root check remains mandatory. Supporting a firmware number does not establish that its graphics runtime honors the same properties.

The app connects only to the existing loopback ADB endpoint on port 5555. Authentication requests stop the connection; no authorization bypass, exploit, daemon installation, or root activation is implemented.

Only these graphics properties are writable:

- `persist.pvr.config.eyebuffer_width`
- `persist.pvr.config.eyebuffer_height`
- `debug.sys.ovrport.fixedtexturewidth`
- `debug.sys.ovrport.fixedtextureheight`

Original values are saved in the app's `state.json`. Each application of settings captures the current values, writes the target, verifies it, and attempts rollback on failure. Launch failures also trigger rollback. Rollback can fail if ADB or the property service becomes unavailable; an error is reported. Original restoration preserves empty values and separate width/height values. Uninstalling the app can remove its backup, so restore before uninstalling if needed.

Resolution properties are global. Apply without launching does not stop or start any game. Apply & launch explicitly stops only the selected target before applying its profile. Saving a profile does not apply it. With automatic mode disabled, normal launches retain the last applied values. Opt-in automatic mode uses the existing privileged IActivityController callback before cold launches; it is not a permanent system service. See [automatic mode safeguards](AUTO_MODE.md). Temporary OVR values disappear on headset reboot. Games may ignore these properties or apply internal multipliers.

The interface separately labels configured and reported refresh rates. Neither is a game FPS measurement. Refresh rate, CPU/GPU, FFR and thermal settings are read-only or untouched.

No mount, unmount, remount, flashing, bootloader changes, system partition modifications, game file edits, or game APK modifications are performed. App storage, normal APK installation and the four properties above are the only relevant writes.

The UI loads only bundled HTML. Navigation, file access and content access are disabled. Shell package names, resolution ranges and saved original values are validated. The bridge exposes a fixed action set, including explicit automatic-mode enable/disable controls. Firmware warning consent is required by the backend as well as the UI for each untested-firmware graphics operation.
