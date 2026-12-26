package ru.local.picotuner;

import java.util.regex.*;
import org.json.JSONObject;

final class BufferMeasurement {
    private static final Pattern SWAPCHAIN = Pattern.compile(
            "oxr_create_swapchain\\(\\).*?width:(\\d+).*?height:(\\d+).*?arraySize:(\\d+)");

    static JSONObject read(String packageName) throws Exception {
        Shell.validatePackage(packageName);
        JSONObject result = new JSONObject();
        result.put("available", false);
        String ids = Shell.run("pidof " + Shell.quote(packageName) + " || true");
        String pid = ids.split("\\s+")[0];
        if (!pid.matches("[0-9]+")) {
            result.put("reason", "notRunning");
            return result;
        }
        String logs = Shell.run("logcat -d -v threadtime --pid=" + pid + " -t 12000");
        for (String line : logs.split("\n")) {
            Matcher match = SWAPCHAIN.matcher(line);
            if (!match.find()) continue;
            int width = Integer.parseInt(match.group(1));
            int height = Integer.parseInt(match.group(2));
            if (width < 256 || height < 256) continue;
            result.put("available", true);
            result.put("width", width);
            result.put("height", height);
            String[] parts = line.trim().split("\\s+");
            result.put("time", parts.length > 1 ? parts[0] + " " + parts[1] : "");
        }
        result.put("pid", Integer.parseInt(pid));
        result.put("package", packageName);
        if (!result.getBoolean("available")) result.put("reason", "noBuffer");
        return result;
    }
}
