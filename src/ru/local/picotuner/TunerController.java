package ru.local.picotuner;

import android.content.*;
import org.json.*;

/** Serial UI operations and opt-in cold-launch automation controls. */
final class TunerController {
    private final Context context;
    private final ProfileStore store;
    private final AutoMode autoMode;

    TunerController(Context context) throws Exception {
        this.context = context;
        store = new ProfileStore(context);
        autoMode = new AutoMode(context);
    }

    private void requireCompatibility(JSONObject request) throws Exception {
        Shell.requireRoot();
        String firmware = Shell.run("getprop ro.build.display.id");
        if (!firmware.equals("5.9.9") && !request.optBoolean("allowUntested", false)) {
            throw new Exception("Confirm the untested firmware warning before changing settings.");
        }
    }

    private JSONObject status() throws Exception {
        Shell.requireRoot();
        JSONObject result = new JSONObject();
        result.put("state", store.read());
        result.put("apps", GameCatalog.list(context));
        String firmware = Shell.run("getprop ro.build.display.id");
        result.put("device", "PICO 4 · " + firmware);
        result.put("firmware", firmware);
        result.put("testedFirmware", firmware.equals("5.9.9"));
        result.put("current", new JSONArray(ResolutionSettings.read()));
        result.put("configuredHz", Shell.run("getprop persist.pvr.config.refresh_rate"));
        result.put("reportedHz", Shell.run("getprop sys.pvr.display.type"));
        result.put("connected", true);
        result.put("automation", autoMode.status());
        return result;
    }

    private void save(String packageName, int resolution) throws Exception {
        JSONObject state = store.read();
        state.getJSONObject("profiles").put(packageName, resolution);
        store.write(state);
        autoMode.sync(state);
    }

    private void apply(JSONObject request, boolean launchGame) throws Exception {
        String packageName = request.getString("package");
        int resolution = request.getInt("resolution");
        Shell.validatePackage(packageName);
        Shell.validateSize(resolution);
        requireCompatibility(request);
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) throw new Exception("Application has no launcher activity");
        autoMode.invalidate();
        String[] before = ResolutionSettings.read();
        JSONObject state = store.read();
        save(packageName, resolution);
        if (launchGame) Shell.run("am force-stop " + Shell.quote(packageName));
        ResolutionSettings.apply(state.getJSONObject("original"), resolution);
        if (launchGame) {
            try {
                String output = Shell.run("am start -W -a android.intent.action.MAIN "
                        + "-c android.intent.category.LAUNCHER -n "
                        + Shell.quote(launch.getComponent().flattenToString()));
                if (output.contains("Error:") || !output.contains("Status: ok")) {
                    throw new Exception("Launch failed: " + output);
                }
            } catch (Exception failure) {
                try {
                    ResolutionSettings.restore(before);
                } catch (Exception rollback) {
                    throw new Exception(failure.getMessage() + "; rollback failed: " + rollback.getMessage());
                }
                throw failure;
            }
        }
        save(packageName, resolution);
    }

    synchronized JSONObject dispatch(JSONObject request) throws Exception {
        String action = request.getString("action");
        JSONObject result = new JSONObject();
        switch (action) {
            case "status":
                result = status();
                break;
            case "measure":
                result.put("measurement", BufferMeasurement.read(request.getString("package")));
                break;
            case "save":
                String packageName = request.getString("package");
                int resolution = request.getInt("resolution");
                Shell.validatePackage(packageName);
                Shell.validateSize(resolution);
                Shell.requireRoot();
                save(packageName, resolution);
                break;
            case "apply":
                apply(request, false);
                break;
            case "launch":
                apply(request, true);
                break;
            case "automation":
                boolean enableAuto = request.getBoolean("enabled");
                if (enableAuto) requireCompatibility(request);
                result.put("automation", autoMode.configure(enableAuto, request.optBoolean("retry"),
                        request.optBoolean("allowUntested"), store.read()));
                break;
            case "restore":
                requireCompatibility(request);
                autoMode.configure(false, false, false, store.read());
                ResolutionSettings.apply(store.read().getJSONObject("original"), 0);
                break;
            default:
                throw new Exception("Unknown action");
        }
        result.put("ok", true);
        return result;
    }
}
