package ru.local.picotuner;

import java.util.Arrays;
import org.json.JSONObject;

/** The complete, fixed allowlist of graphics properties this app can write. */
final class ResolutionSettings {
    private static final String[] KEYS = {
        "persist.pvr.config.eyebuffer_width", "persist.pvr.config.eyebuffer_height",
        "debug.sys.ovrport.fixedtexturewidth", "debug.sys.ovrport.fixedtextureheight"
    };
    private static final String[] FIELDS = {"width", "height", "ovr_width", "ovr_height"};

    private static void validate(String value) throws Exception {
        if (!value.matches("[0-9]{0,5}")) {
            throw new Exception("Invalid original property value");
        }
    }

    static String[] read() throws Exception {
        StringBuilder command = new StringBuilder();
        for (int index = 0; index < KEYS.length; index++) {
            if (index > 0) command.append("; ");
            command.append("printf 'K").append(index).append("=%s\\n' \"$(getprop ")
                    .append(KEYS[index]).append(")\"");
        }
        String[] values = {"", "", "", ""};
        boolean[] found = new boolean[KEYS.length];
        for (String line : Shell.run(command.toString()).split("\n")) {
            for (int index = 0; index < KEYS.length; index++) {
                if (line.startsWith("K" + index + "=")) {
                    values[index] = line.substring(3);
                    found[index] = true;
                }
            }
        }
        for (int index = 0; index < values.length; index++) {
            if (!found[index]) throw new Exception("Incomplete property snapshot");
            validate(values[index]);
        }
        return values;
    }

    private static void write(String[] values) throws Exception {
        for (String value : values) validate(value);
        StringBuilder command = new StringBuilder();
        for (int index = 0; index < KEYS.length; index++) {
            if (index > 0) command.append(" && ");
            command.append("setprop ").append(KEYS[index]).append(" ")
                    .append(Shell.quote(values[index]));
        }
        Shell.run(command.toString());
        if (!Arrays.equals(read(), values)) {
            throw new Exception("Graphics property verification failed");
        }
    }

    static JSONObject snapshot() throws Exception {
        String[] values = read();
        JSONObject original = new JSONObject();
        for (int index = 0; index < FIELDS.length; index++) original.put(FIELDS[index], values[index]);
        return original;
    }

    static void restore(String[] values) throws Exception {
        write(values);
    }

    static void apply(JSONObject original, int resolution) throws Exception {
        Shell.validateSize(resolution);
        Shell.requireRoot();
        String[] before = read();
        String[] target = new String[4];
        for (int index = 0; index < FIELDS.length; index++) {
            target[index] = resolution == 0 ? original.getString(FIELDS[index]) : "" + resolution;
        }
        try {
            write(target);
        } catch (Exception failure) {
            try {
                write(before);
            } catch (Exception rollback) {
                throw new Exception(failure.getMessage() + "; rollback failed: " + rollback.getMessage());
            }
            throw failure;
        }
    }
}
