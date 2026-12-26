package ru.local.picotuner;

import android.app.Instrumentation;
import android.os.Bundle;
import java.lang.reflect.*;
import org.json.JSONObject;

/** Separate, same-signature instrumentation APK. Never included in production. */
public class DeviceSmoke extends Instrumentation {
    private Bundle options;

    @Override public void onCreate(Bundle arguments) {
        options = arguments;
        start();
    }

    @Override public void onStart() {
        Bundle output = new Bundle();
        try {
            Class<?> type = getTargetContext().getClassLoader().loadClass("ru.local.picotuner.TunerController");
            Constructor<?> constructor = type.getDeclaredConstructor(android.content.Context.class);
            constructor.setAccessible(true);
            Object controller = constructor.newInstance(getTargetContext());
            Method dispatch = type.getDeclaredMethod("dispatch", JSONObject.class);
            dispatch.setAccessible(true);
            String action = options.getString("action", "status");
            JSONObject request = new JSONObject().put("action", action.equals("status") ? "status" : "automation");
            if (!action.equals("status")) {
                request.put("enabled", action.equals("enable"));
                request.put("retry", options.getString("retry", "false").equals("true"));
            }
            JSONObject response = (JSONObject) dispatch.invoke(controller, request);
            if (!response.getBoolean("ok")) throw new Exception("Backend rejected request");
            output.putString("automation", response.getJSONObject("automation").toString());
            output.putString("result", "PASS");
            finish(0, output);
        } catch (Throwable failure) {
            output.putString("result", "FAIL: " + failure);
            failure.printStackTrace();
            finish(1, output);
        }
    }
}
