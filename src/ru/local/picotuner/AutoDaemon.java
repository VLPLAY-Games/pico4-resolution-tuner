package ru.local.picotuner;

import android.content.Intent;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;

/** Root helper: synchronous cold-launch hook, no system-file edits or boot installation. */
public final class AutoDaemon extends Binder {
    private static final String DESCRIPTOR = "android.app.IActivityController";
    private static final String[] KEYS = {
        "persist.pvr.config.eyebuffer_width", "persist.pvr.config.eyebuffer_height",
        "debug.sys.ovrport.fixedtexturewidth", "debug.sys.ovrport.fixedtextureheight"
    };
    private static final String[] FIELDS = {"width", "height", "ovr_width", "ovr_height"};
    private final Map<Integer, String> transactions = new HashMap<>();
    private final Method get;
    private final Method set;
    private final AtomicLong busySince = new AtomicLong();
    private final AtomicLong workerSince = new AtomicLong();
    private final File config;
    private final File status;
    private volatile Map<String, String[]> targets = Collections.emptyMap();
    private volatile boolean enabled;
    private volatile boolean retryEnabled;
    private volatile long launchSerial;
    private volatile long revision;
    private volatile Attempt pending;
    private volatile String result = "starting";
    private volatile String lastPackage = "";
    private volatile String error = "";
    private volatile long duration;
    private int restartCount;
    private Object service;
    private Method register;

    private static final class Attempt {
        final String packageName;
        final String component;
        final String[] target;
        final long serial;
        final long created = SystemClock.elapsedRealtime();
        final boolean failed;
        final long revision;
        final StartupRetry budget = new StartupRetry();
        int pid;

        Attempt(String name, String component, String[] target, long serial, boolean failed, long revision) {
            this.packageName = name;
            this.component = component;
            this.target = target;
            this.serial = serial;
            this.failed = failed;
            this.revision = revision;
        }
    }

    AutoDaemon(File config) throws Exception {
        this.config = config;
        status = new File(config.getParentFile(), "auto-status.json");
        Class<?> properties = Class.forName("android.os.SystemProperties");
        get = properties.getMethod("get", String.class);
        set = properties.getMethod("set", String.class, String.class);
        if (android.os.Process.myUid() != 0 || !"A8110".equals(get.invoke(null, "ro.product.model"))) {
            throw new Exception("Root and PICO 4 A8110 required");
        }
        Class<?> stub = Class.forName(DESCRIPTOR + "$Stub");
        for (Field field : stub.getDeclaredFields()) {
            if (field.getName().startsWith("TRANSACTION_")) {
                field.setAccessible(true);
                transactions.put(field.getInt(null), field.getName().substring(12));
            }
        }
    }

    private static int pid(String name) {
        File[] processes = new File("/proc").listFiles();
        if (processes == null) return -1;
        for (File process : processes) {
            if (!process.getName().matches("[0-9]+")) continue;
            try (InputStream input = new FileInputStream(new File(process, "cmdline"))) {
                byte[] bytes = new byte[256];
                int count = input.read(bytes);
                int end = 0;
                while (end < count && bytes[end] != 0) end++;
                if (name.equals(new String(bytes, 0, end, StandardCharsets.UTF_8))) {
                    return Integer.parseInt(process.getName());
                }
            } catch (Exception ignored) { }
        }
        return -1;
    }

    private String[] values() throws Exception {
        String[] value = new String[4];
        for (int i = 0; i < 4; i++) value[i] = (String) get.invoke(null, KEYS[i]);
        validate(value);
        return value;
    }

    private static void validate(String[] values) throws Exception {
        for (String value : values) {
            if (value == null || !value.matches("[0-9]{0,5}")) throw new Exception("Invalid property value");
        }
    }

    private void writeValues(String[] target) throws Exception {
        validate(target);
        for (int i = 0; i < 4; i++) set.invoke(null, KEYS[i], target[i]);
        if (!Arrays.equals(values(), target)) throw new Exception("Resolution property verification failed");
    }

    private synchronized void apply(String[] target) throws Exception {
        String[] before = values();
        try {
            writeValues(target);
        } catch (Exception failure) {
            try { writeValues(before); }
            catch (Exception rollback) {
                throw new Exception("Apply and rollback failed: " + failure + "; " + rollback);
            }
            throw failure;
        }
    }

    private synchronized void reload() throws Exception {
        JSONObject options = AutoMode.read(config);
        enabled = options.optBoolean("enabled");
        retryEnabled = options.optBoolean("retry");
        revision = options.optLong("revision");
        if (!enabled) return;
        String firmware = (String) get.invoke(null, "ro.build.display.id");
        if (!firmware.equals("5.9.9") && !options.optBoolean("allowUntested")) {
            throw new Exception("Untested firmware was not acknowledged");
        }
        JSONObject profiles = options.getJSONObject("profiles");
        JSONObject original = options.getJSONObject("original");
        Map<String, String[]> next = new HashMap<>();
        Iterator<String> names = profiles.keys();
        while (names.hasNext()) {
            String name = names.next();
            Shell.validatePackage(name);
            int resolution = profiles.getInt(name);
            Shell.validateSize(resolution);
            String[] target = new String[4];
            for (int i = 0; i < 4; i++) target[i] = resolution == 0 ? original.getString(FIELDS[i]) : "" + resolution;
            validate(target);
            next.put(name, target);
        }
        targets = Collections.unmodifiableMap(next);
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == INTERFACE_TRANSACTION) {
            reply.writeString(DESCRIPTOR);
            return true;
        }
        String method = transactions.get(code);
        if (method == null) return super.onTransact(code, data, reply, flags);
        data.enforceInterface(DESCRIPTOR);
        if (method.equals("activityStarting")) {
            Intent intent = data.readInt() != 0 ? Intent.CREATOR.createFromParcel(data) : null;
            String name = data.readString();
            if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                    && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
                busySince.set(SystemClock.elapsedRealtime());
                try { coldLaunch(name, intent); }
                finally { busySince.set(0); }
            }
        }
        // Preserve normal Android crash/ANR/watchdog behavior; never deny a launch.
        reply.writeNoException();
        if (method.equals("activityStarting") || method.equals("activityResuming") || method.equals("appCrashed")) {
            reply.writeInt(1);
        } else {
            reply.writeInt(method.equals("systemNotResponding") ? -1 : 0);
        }
        return true;
    }

    private synchronized void coldLaunch(String name, Intent intent) {
        long serial = ++launchSerial;
        String[] target = targets.get(name);
        if (!enabled || target == null) return;
        try {
            if (pid(name) > 0) {
                result = "skippedRunning";
                lastPackage = name;
                return;
            }
            boolean failed = false;
            try {
                apply(target);
                result = "applied";
                error = "";
            } catch (Exception failure) {
                failed = true;
                result = "applyFailed";
                error = failure.toString();
            }
            lastPackage = name;
            duration = SystemClock.elapsedRealtime() - busySince.get();
            String component = intent.getComponent() == null ? "" : intent.getComponent().flattenToString();
            pending = new Attempt(name, component, target, serial, failed, revision);
        } finally {
            busySince.set(0);
        }
    }

    private static void command(String... args) throws Exception {
        java.lang.Process child = new ProcessBuilder(args).redirectErrorStream(true)
                .redirectOutput(new File("/dev/null")).start();
        if (!child.waitFor(3, TimeUnit.SECONDS)) {
            child.destroyForcibly();
            throw new Exception("Activity command timeout");
        }
        if (child.exitValue() != 0) throw new Exception("Activity command failed");
    }

    private void checkRetry() throws Exception {
        Attempt attempt = pending;
        if (attempt == null) return;
        long age = SystemClock.elapsedRealtime() - attempt.created;
        if (age > 6000 || attempt.serial != launchSerial || attempt.revision != revision) {
            pending = null;
            return;
        }
        int currentPid = pid(attempt.packageName);
        if (currentPid <= 0) return;
        if (attempt.pid == 0) attempt.pid = currentPid;
        boolean confirmedFailure = !Arrays.equals(values(), attempt.target);
        if (!confirmedFailure) return;
        // No inference from buffer dimensions: a menu multiplier or missing logs is not a failure.
        if (!attempt.component.matches("[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+")) return;
        reload();
        if (!attempt.budget.claim(enabled && retryEnabled, true, attempt.serial == launchSerial && attempt.revision == revision,
                attempt.pid, currentPid, age)) return;
        workerSince.set(SystemClock.elapsedRealtime());
        try {
            apply(attempt.target);
        } finally {
            workerSince.set(0);
        }
        // Recheck immediately before stopping anything. Only the initial, same-PID launch is eligible.
        reload();
        if (!enabled || !retryEnabled || attempt.serial != launchSerial || attempt.revision != revision
                || pid(attempt.packageName) != attempt.pid
                || SystemClock.elapsedRealtime() - attempt.created > 6000) return;
        pending = null;
        command("/system/bin/am", "force-stop", attempt.packageName);
        // Suppress retry scheduling for the replacement launch to make loops impossible.
        retryEnabled = false;
        suppressedUntil = SystemClock.elapsedRealtime() + 10000;
        restartCount++;
        command("/system/bin/am", "start", "-a", Intent.ACTION_MAIN, "-c", Intent.CATEGORY_LAUNCHER,
                "-n", attempt.component);
        result = "retried";
    }

    private volatile long suppressedUntil;

    private void publish(boolean running) throws Exception {
        JSONObject value = new JSONObject().put("running", running).put("pid", android.os.Process.myPid())
                .put("heartbeat", SystemClock.elapsedRealtime()).put("revision", revision).put("result", result)
                .put("package", lastPackage).put("durationMs", duration).put("restarts", restartCount)
                .put("error", error);
        AutoMode.write(status, value);
    }

    private void run() throws Exception {
        reload();
        if (!enabled) return;
        Class<?> controller = Class.forName(DESCRIPTOR);
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(controller.getClassLoader(), new Class<?>[]{controller},
                (object, method, args) -> method.getName().equals("asBinder") ? this : null);
        service = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
        register = service.getClass().getMethod("setActivityController", controller, boolean.class);
        Thread watchdog = new Thread(() -> {
            while (true) {
                long start = busySince.get();
                long worker = workerSince.get();
                long now = SystemClock.elapsedRealtime();
                if ((start != 0 && now - start > 300) || (worker != 0 && now - worker > 300)) {
                    Runtime.getRuntime().halt(2);
                }
                try { Thread.sleep(20); } catch (InterruptedException ignored) { return; }
            }
        }, "PicoAutoWatchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        register.invoke(service, proxy, false);
        result = "ready";
        long lastPublished = 0;
        String lastPublishedResult = "";
        try {
            while (enabled) {
                reload();
                if (!enabled) break;
                if (SystemClock.elapsedRealtime() >= suppressedUntil) checkRetry();
                else pending = null;
                long now = SystemClock.elapsedRealtime();
                if (now - lastPublished >= 1000 || !result.equals(lastPublishedResult)) {
                    publish(true);
                    lastPublished = now;
                    lastPublishedResult = result;
                }
                Thread.sleep(250);
            }
            result = "disabled";
        } finally {
            enabled = false;
            pending = null;
            register.invoke(service, null, false);
            publish(false);
        }
    }

    public static void main(String[] args) {
        try {
            if (args.length != 1) throw new Exception("One app-private configuration path required");
            File config = new File(args[0]).getCanonicalFile();
            File expected = new File("/data/user/0/ru.local.picotuner/files/auto.json").getCanonicalFile();
            if (!config.equals(expected)) throw new Exception("Unexpected configuration path");
            try (RandomAccessFile lockFile = new RandomAccessFile(new File(config.getParentFile(), "auto.lock"), "rw");
                    FileLock lock = lockFile.getChannel().tryLock()) {
                if (lock == null) throw new Exception("Automatic mode is already running");
                new AutoDaemon(config).run();
            }
        } catch (Exception failure) {
            failure.printStackTrace();
        } finally {
            // Exit also releases Binder references if graceful unregister was unavailable.
            System.exit(0);
        }
    }
}
