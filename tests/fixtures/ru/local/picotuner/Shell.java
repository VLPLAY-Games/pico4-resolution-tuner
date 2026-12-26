package ru.local.picotuner;

import java.util.LinkedHashMap;
import java.util.Map;

/** Simulated property service for transaction fault injection. Never executes shell commands. */
final class Shell {
    static final Map<String, String> properties = new LinkedHashMap<>();
    static int failAfter = -1;
    static boolean ignoreNextWrite;
    static boolean incompleteRead;
    static int writes;

    static void reset(String width, String height, String ovrWidth, String ovrHeight) {
        properties.clear();
        properties.put("persist.pvr.config.eyebuffer_width", width);
        properties.put("persist.pvr.config.eyebuffer_height", height);
        properties.put("debug.sys.ovrport.fixedtexturewidth", ovrWidth);
        properties.put("debug.sys.ovrport.fixedtextureheight", ovrHeight);
        failAfter = -1;
        ignoreNextWrite = false;
        incompleteRead = false;
        writes = 0;
    }

    static void requireRoot() { }

    static void validateSize(int resolution) throws Exception {
        if (resolution != 0 && (resolution < 1024 || resolution > 3072)) {
            throw new Exception("Invalid resolution");
        }
    }

    static String quote(String value) {
        return "'" + value + "'";
    }

    static String run(String command) throws Exception {
        if (command.startsWith("printf")) {
            StringBuilder output = new StringBuilder();
            int index = 0;
            for (String value : properties.values()) {
                if (incompleteRead && index == 3) break;
                output.append("K").append(index++).append("=").append(value).append("\n");
            }
            return output.toString().trim();
        }
        if (!command.startsWith("setprop")) throw new AssertionError("Unexpected command: " + command);
        for (String part : command.split(" && ")) {
            String[] words = part.split(" ", 3);
            if (!properties.containsKey(words[1])) throw new AssertionError("Property outside allowlist");
            if (failAfter == 0) {
                failAfter = -1;
                throw new Exception("Simulated property service failure");
            }
            if (failAfter > 0) failAfter--;
            writes++;
            if (ignoreNextWrite) {
                ignoreNextWrite = false;
                continue;
            }
            properties.put(words[1], words[2].substring(1, words[2].length() - 1));
        }
        return "";
    }
}
