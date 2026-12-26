package ru.local.picotuner;

import android.content.Context;
import android.os.SystemClock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Opt-in controls. Only app-private files and the existing root-ADB endpoint are used. */
final class AutoMode {
    private final Context context;
    private final File config;
    private final File status;

    AutoMode(Context context) {
        this.context = context;
        config = new File(context.getFilesDir(), "auto.json");
        status = new File(context.getFilesDir(), "auto-status.json");
    }

    static JSONObject read(File file) throws Exception {
        try (InputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > 65536) throw new IOException("Auto mode file exceeds limit");
                output.write(buffer, 0, count);
            }
            return new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    static void write(File file, JSONObject value) throws Exception {
        File temporary = new File(file.getPath() + ".new");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(value.toString().getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        // Root-produced status is readable by the app; the enclosing directory is app-private.
        temporary.setReadable(true, false);
        if (!temporary.renameTo(file)) throw new IOException("Cannot save automatic mode state");
    }

    private JSONObject options() throws Exception {
        return config.exists() ? read(config) : new JSONObject().put("enabled", false).put("retry", false);
    }

    JSONObject status() throws Exception {
        JSONObject value = status.exists() ? read(status) : new JSONObject();
        long age = SystemClock.elapsedRealtime() - value.optLong("heartbeat", -10000);
        boolean running = value.optBoolean("running") && age >= 0 && age < 4000;
        value.put("running", running);
        value.put("enabled", running && options().optBoolean("enabled"));
        value.put("retry", options().optBoolean("retry"));
        return value;
    }

    void invalidate() throws Exception {
        JSONObject value = options();
        value.put("revision", value.optLong("revision") + 1);
        write(config, value);
    }

    void sync(JSONObject state) throws Exception {
        JSONObject value = options();
        value.put("revision", value.optLong("revision") + 1);
        value.put("profiles", state.getJSONObject("profiles"));
        value.put("original", state.getJSONObject("original"));
        write(config, value);
        long deadline = SystemClock.elapsedRealtime() + 2000;
        while (status().optBoolean("running") && status().optLong("revision", -1) != value.getLong("revision")
                && SystemClock.elapsedRealtime() < deadline) Thread.sleep(100);
        if (status().optBoolean("running") && status().optLong("revision", -1) != value.getLong("revision")) {
            throw new Exception("Automatic mode did not acknowledge updated profiles");
        }
    }

    JSONObject configure(boolean enabled, boolean retry, boolean allowUntested, JSONObject state) throws Exception {
        JSONObject value = options();
        value.put("enabled", enabled);
        value.put("retry", retry);
        value.put("allowUntested", allowUntested);
        value.put("revision", value.optLong("revision") + 1);
        value.put("profiles", state.getJSONObject("profiles"));
        value.put("original", state.getJSONObject("original"));
        write(config, value);
        if (enabled && !status().optBoolean("running")) {
            String log = new File(context.getFilesDir(), "auto-start.log").getPath();
            Shell.run("/system/bin/setsid /system/bin/env CLASSPATH=" + Shell.quote(context.getApplicationInfo().sourceDir)
                    + " /system/bin/app_process /system/bin --nice-name=pico-tuner-auto "
                    + "ru.local.picotuner.AutoDaemon " + Shell.quote(config.getPath())
                    + " > " + Shell.quote(log) + " 2>&1 < /dev/null & sleep 0.2");
        }
        long deadline = SystemClock.elapsedRealtime() + (enabled ? 4000 : 2000);
        while (status().optBoolean("running") != enabled && SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(100);
        }
        JSONObject result = status();
        if (!enabled && result.optBoolean("running")) {
            int pid = result.optInt("pid", -1);
            if (pid > 1) {
                Shell.run("if [ \"$(tr '\\000' '\\n' < /proc/" + pid
                        + "/cmdline | head -n 1)\" = 'pico-tuner-auto' ]; then kill -9 " + pid + "; fi");
            }
            write(status, new JSONObject().put("running", false).put("result", "disabled"));
        } else if (enabled && !result.optBoolean("running")) {
            value.put("enabled", false);
            write(config, value);
            throw new Exception("Automatic mode failed to start; see auto-start.log in app storage");
        }
        return status();
    }
}
