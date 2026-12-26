package org.json;

import java.util.HashMap;
import java.util.Map;

/** JVM test fixture: only the string storage needed by resolution transactions. Not packaged in APK. */
public class JSONObject {
    private final Map<String, String> values = new HashMap<>();

    public JSONObject put(String key, String value) {
        values.put(key, value);
        return this;
    }

    public String getString(String key) throws Exception {
        if (!values.containsKey(key)) throw new Exception("Missing field: " + key);
        return values.get(key);
    }
}
