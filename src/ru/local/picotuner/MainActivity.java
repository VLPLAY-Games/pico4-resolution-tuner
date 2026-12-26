package ru.local.picotuner;

import android.app.*;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.webkit.*;
import org.json.JSONObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Local UI and native, named confirmation dialogs. */
public class MainActivity extends Activity {
    private WebView web;
    private TunerController controller;
    private SharedPreferences preferences;

    public class Bridge {
        @JavascriptInterface
        public String call(String json) {
            try {
                JSONObject request = new JSONObject(json);
                if (request.getString("action").equals("language")) {
                    String language = request.getString("value");
                    if (!language.equals("en") && !language.equals("ru")) {
                        throw new Exception("Unsupported language");
                    }
                    preferences.edit().putString("language", language).apply();
                    return "{\"ok\":true}";
                }
                JSONObject result = controller.dispatch(request);
                if (request.getString("action").equals("status")) {
                    result.put("language", preferences.getString("language", "en"));
                }
                return result.toString();
            } catch (Exception error) {
                JSONObject result = new JSONObject();
                try {
                    result.put("ok", false);
                    result.put("error", error.getMessage() == null ? error.toString() : error.getMessage());
                } catch (Exception ignored) { }
                android.util.Log.e("PicoTuner", "Bridge operation failed", error);
                return result.toString();
            }
        }
    }

    @Override
    public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        try {
            preferences = getSharedPreferences("ui", MODE_PRIVATE);
            controller = new TunerController(this);
            web = new WebView(this);
            web.setBackgroundColor(0xff101726);
            web.getSettings().setJavaScriptEnabled(true);
            web.getSettings().setAllowFileAccess(false);
            web.getSettings().setAllowContentAccess(false);
            web.getSettings().setDomStorageEnabled(false);
            web.addJavascriptInterface(new Bridge(), "PicoNative");
            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                    boolean russian = preferences.getString("language", "en").equals("ru");
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("PICO Tuner")
                            .setMessage(message)
                            .setPositiveButton(russian ? "Продолжить" : "Continue", (dialog, which) -> result.confirm())
                            .setNegativeButton(russian ? "Отмена" : "Cancel", (dialog, which) -> result.cancel())
                            .setOnCancelListener(dialog -> result.cancel())
                            .show();
                    return true;
                }
            });
            web.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return true;
                }
            });
            setContentView(web);
            try (InputStream input = getAssets().open("index.html")) {
                web.loadDataWithBaseURL("https://pico.local/",
                        new String(ProfileStore.readAll(input), StandardCharsets.UTF_8).replace(
                                "let language = 'en';", "let language = '"
                                + preferences.getString("language", "en") + "';"),
                        "text/html", "UTF-8", null);
            }
        } catch (Exception error) {
            android.widget.TextView message = new android.widget.TextView(this);
            message.setText(error.toString());
            setContentView(message);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("if(typeof refresh === 'function') refresh();", null);
    }

    @Override
    public void onBackPressed() {
        boolean russian = preferences != null && preferences.getString("language", "en").equals("ru");
        new AlertDialog.Builder(this)
                .setTitle("PICO Tuner")
                .setMessage(russian ? "Закрыть приложение? Последнее разрешение останется активным."
                        : "Close the app? The last applied resolution will remain active.")
                .setPositiveButton(russian ? "Закрыть" : "Close", (dialog, which) -> finish())
                .setNegativeButton(russian ? "Остаться" : "Stay", null)
                .show();
    }
}
