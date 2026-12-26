package ru.local.picotuner;

import android.content.Context;
import android.content.pm.*;
import java.util.ArrayList;
import java.util.Collections;
import org.json.*;

final class GameCatalog {
    static JSONArray list(Context context) throws Exception {
        PackageManager manager = context.getPackageManager();
        ArrayList<JSONObject> games = new ArrayList<>();
        for (ApplicationInfo info : manager.getInstalledApplications(0)) {
            if (info.packageName.equals(context.getPackageName())
                    || manager.getLaunchIntentForPackage(info.packageName) == null) continue;
            PackageInfo installed = manager.getPackageInfo(info.packageName, 0);
            JSONObject game = new JSONObject();
            game.put("package", info.packageName);
            game.put("name", manager.getApplicationLabel(info).toString());
            game.put("version", installed.versionName == null ? "—" : installed.versionName);
            game.put("versionCode", android.os.Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode);
            game.put("system", (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
            games.add(game);
        }
        Collections.sort(games, (a, b) -> a.optString("name").compareToIgnoreCase(b.optString("name")));
        return new JSONArray(games);
    }
}
