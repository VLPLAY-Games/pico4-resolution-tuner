package ru.local.picotuner;

import java.util.UUID;

/** Checked commands through the existing loopback root-ADB connection. */
final class Shell {
    static String quote(String text) {
        return "'" + text.replace("'", "'\\''") + "'";
    }

    static String run(String command) throws Exception {
        String marker = "PT_EXIT_" + UUID.randomUUID().toString().replace("-", "");
        String output = LocalAdb.shell("( " + command + " ); rc=$?; printf '\\n"
                + marker + "%s\\n' \"$rc\"");
        int position = output.lastIndexOf("\n" + marker);
        if (position < 0 || !output.substring(position + 1 + marker.length()).trim().equals("0")) {
            throw new Exception("Command failed: " + output);
        }
        return output.substring(0, position).trim();
    }

    static void requireRoot() throws Exception {
        if (!run("getprop ro.product.model").equals("A8110")) {
            throw new Exception("This application supports PICO 4 (A8110) only.");
        }
        if (!run("id -u").equals("0")) {
            throw new Exception("Root ADB is required. Check your existing ADB configuration.");
        }
    }

    static void validatePackage(String name) throws Exception {
        if (!name.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")) {
            throw new Exception("Invalid package name");
        }
    }

    static void validateSize(int size) throws Exception {
        if (size != 0 && (size < 1024 || size > 3072)) {
            throw new Exception("Resolution must be 1024–3072, or 0 for the original values.");
        }
    }
}
