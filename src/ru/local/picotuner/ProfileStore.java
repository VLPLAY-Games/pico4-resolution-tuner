package ru.local.picotuner;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Profiles and the original settings live only in this application's data. */
final class ProfileStore {
    private final Context context;
    private final File file;

    ProfileStore(Context context) throws IOException {
        this.context = context;
        File folder = context.getExternalFilesDir(null);
        if (folder == null) throw new IOException("Application storage is unavailable");
        file = new File(folder, "state.json");
    }

    static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    JSONObject read() throws Exception {
        if (file.exists()) {
            JSONObject state;
            try (InputStream input = new FileInputStream(file)) {
                state = new JSONObject(new String(readAll(input), StandardCharsets.UTF_8));
            }
            JSONObject original = state.getJSONObject("original");
            if (!original.has("ovr_width") || !original.has("ovr_height")) {
                String[] current = ResolutionSettings.read();
                if (!original.has("ovr_width")) original.put("ovr_width", current[2]);
                if (!original.has("ovr_height")) original.put("ovr_height", current[3]);
                write(state);
            }
            return state;
        }
        JSONObject state = new JSONObject();
        state.put("original", ResolutionSettings.snapshot());
        try (InputStream input = context.getAssets().open("defaults.json")) {
            state.put("profiles", new JSONObject(new String(readAll(input), StandardCharsets.UTF_8)));
        }
        write(state);
        return state;
    }

    void write(JSONObject state) throws Exception {
        File temporary = new File(file.getPath() + ".new");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(state.toString(2).getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        if (!temporary.renameTo(file)) throw new IOException("Cannot save profiles");
    }
}
