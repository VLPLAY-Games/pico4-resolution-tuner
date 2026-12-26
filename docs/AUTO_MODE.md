# Automatic profiles

Enable **Automatic profiles for normal launches** in the headset app. Save a profile, close the game normally, and open it from the PICO library or file manager. No PC application is needed. The helper runs until disabled, stopped by its watchdog, or the headset reboots; re-enable it after reboot. It does not install a boot service or obtain root.

The existing root-ADB endpoint starts an app-process helper in a separate session via `setsid`. The helper registers the privileged, nonpublic Android `IActivityController` callback with monkey mode off. Profile data and original values are copied to app-private storage; updates are validated and acknowledged. The callback applies only valid, saved profiles on MAIN/LAUNCHER intents, only when no process with the target package name already exists. It uses the same four resolution properties as manual mode. Running games are never intentionally stopped by the pre-launch callback.

The callback makes no ActivityManager calls, does not run shell commands, and does not write files. It reads procfs and gets/sets resolution properties directly. Failed writes attempt rollback. A separate watchdog terminates only this helper if a callback or a property retry operation exceeds 300 ms (checked every 20 ms). Android can then continue launch after the dead callback is detected. The helper never denies a launch. It preserves normal crash, ANR and watchdog responses. Configuration/status errors stop the helper and attempt to detach it.

This is a system-wide, privileged debug interface, not a public Android application API. It can conflict with other activity controllers, such as `am monitor` or monkey tools; do not use them simultaneously. There is only one controller slot. Availability and behavior on firmware other than 5.9.9 require separate validation. Existing services or prewarmed game processes are treated conservatively as running sessions and skipped.

## Optional startup retry

The separate retry switch requires confirmation and defaults off. It allows at most one retry during the first six seconds of the same new launch, for the same PID and unchanged profile revision, only if reading the four properties proves that they differ from the intended values. An apply exception by itself, unavailable logs, game FPS, and different menu/buffer dimensions do not trigger retries.

Before stopping the newly launched target, the helper reapplies and verifies the properties. If that fails, it does not restart the game. It rechecks enabled state, profile revision, launch identity, PID and deadline immediately before the force-stop. Only the selected newly started package is stopped and launched again with its recorded launcher component. A suppression period prevents retries of the replacement launch. No delayed retry is allowed for an old running session.

Correct properties do not prove every game honors them. An unsupported renderer with a different buffer is reported through the existing buffer check; it does not cause speculative restarts. A very early retry can interrupt startup: keep the optional retry off if uninterrupted startup is more important.

## Disable and restore

Switch automatic mode off to unregister the callback and exit the helper. Pending retries are cancelled. If graceful shutdown does not complete, the app can terminate only a PID whose command line exactly identifies its own helper. Turning it off keeps the last resolution. **Restore original resolution** first disables automatic mode, then restores the saved originals. Profiles remain saved.

A helper crash or reboot does not automatically restart it. There is no mount, unmount, remount, SELinux change, firmware edit, game APK edit, or system-partition modification.
