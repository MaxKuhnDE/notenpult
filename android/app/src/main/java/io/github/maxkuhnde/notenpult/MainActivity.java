package io.github.maxkuhnde.notenpult;

import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocketFactory;

/**
 * Notenpult for Android: the user interface of the Windows app (renderer/, bundled into
 * assets/www by scripts/build-android-web.js) in a WebView.
 *
 * <ul>
 * <li>https://notenpult.local/… is answered here: app files from assets/www, sheets from
 *     /library/&lt;file&gt; (files/Notenpult/Noten).</li>
 * <li>window.NotenpultAndroid is the bridge for renderer/js/store.js (androidBackend). Calls that
 *     need a dialog answer later through window.__npResolve(id, json).</li>
 * <li>Data layout as on Windows: files/Notenpult/notenpult.json, Noten/, Anmerkungen/.</li>
 * </ul>
 * Runs on Android 5.0 (API 21) – its WebView can be updated up to Chrome 95.
 */
public class MainActivity extends Activity {
    private static final String TAG = "Notenpult";
    private static final String HOST = "notenpult.local";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final String DATA = "Notenpult";
    private static final int REQ_PICK = 1;
    private static final int REQ_EXPORT = 2;
    private static final int REQ_IMPORT = 3;
    private static final String RELEASE_API = "https://api.github.com/repos/MaxKuhnDE/notenpult/releases/latest";
    private static final String DOWNLOAD_PREFIX = "https://github.com/MaxKuhnDE/notenpult/releases/download/";

    private static final Pattern SAFE_FILE = Pattern.compile("[A-Za-z0-9_-]{1,64}\\.[a-z0-9]{1,5}");
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final String[] SHEET_TYPES = {"application/pdf", "image/jpeg", "image/png", "image/webp"};
    private static final Map<String, String> MIME = new HashMap<>();

    static {
        MIME.put("html", "text/html");
        MIME.put("js", "application/javascript");
        MIME.put("mjs", "application/javascript");
        MIME.put("css", "text/css");
        MIME.put("json", "application/json");
        MIME.put("pdf", "application/pdf");
        MIME.put("png", "image/png");
        MIME.put("jpg", "image/jpeg");
        MIME.put("jpeg", "image/jpeg");
        MIME.put("webp", "image/webp");
        MIME.put("svg", "image/svg+xml");
        MIME.put("ttf", "font/ttf");
        MIME.put("wasm", "application/wasm");
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** "Im WLAN teilen": host start/stop and the receiver's steps, one after another. */
    private final ExecutorService lan = Executors.newSingleThreadExecutor();
    private final SecureRandom random = new SecureRandom();
    private WebView web;
    private boolean webGone; // the page's process ended (Android 8+): the activity starts over
    private FaceTracker face; // turning pages by face, natively (FaceTracker), made on first use
    private String pendingFaceOptions; // waiting for the camera permission
    private File root;
    private File dataDir;
    private File sheetDir;
    private File annDir;
    private File dbFile;
    private String pickCallback;
    private String exportCallback;
    private String importCallback;
    private boolean fullscreen;
    private volatile boolean hardwareCapture; // remote.js: volume/media keys go to the page
    private SSLSocketFactory tls;
    private LanHost lanHost; // only on the lan thread
    private WifiManager.MulticastLock multicast; // only on the lan thread
    private volatile LanClient.Session lanSession;
    private volatile boolean lanDownloading;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = getFilesDir();
        Preset.recover(root, DATA);
        dataDir = new File(root, DATA);
        sheetDir = new File(dataDir, "Noten");
        annDir = new File(dataDir, "Anmerkungen");
        dbFile = new File(dataDir, "notenpult.json");
        sheetDir.mkdirs();
        annDir.mkdirs();
        if (state == null) ApkProvider.updateFile(this).delete(); // installed (or given up) by now
        if (state == null && dbFile.isFile()) {
            // One rolling backup of the library index per start (as on Windows).
            try {
                writeText(new File(dataDir, "notenpult.backup.json"), readText(dbFile));
            } catch (IOException e) {
                Log.w(TAG, "backup", e);
            }
        }

        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true);
        }
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#1c1b1f"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(v -> true); // no text selection / context menu on long press
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100); // Android's font size setting must not scale the layout
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new Bridge(), "NotenpultAndroid");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i(TAG, m.message() + " (" + m.sourceId() + ":" + m.lineNumber() + ")");
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                answerPermissionRequest(request);
            }
        });
        setContentView(web);
        web.loadUrl(START_URL);
    }

    // ---------- lifecycle ----------

    @Override
    protected void onPause() {
        // Android may end the app while it is in the background: write pending changes now.
        if (!webGone) web.evaluateJavascript("window.__npFlush && window.__npFlush()", null);
        if (face != null) face.suspend(); // other apps may want the camera now
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (face != null) face.resume();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && fullscreen) applyFullscreen();
    }

    // ---------- camera (face.js), microphone (tuner.js), MIDI (remote.js) for our own page ----------

    private static final int REQ_MEDIA = 7;
    private PermissionRequest pendingMedia;
    private String[] pendingGrant;

    private void answerPermissionRequest(PermissionRequest request) {
        if (!HOST.equals(request.getOrigin().getHost())) {
            request.deny();
            return;
        }
        List<String> grant = new ArrayList<>();
        List<String> needed = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                grant.add(r);
                needed.add(Manifest.permission.CAMERA);
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                grant.add(r);
                needed.add(Manifest.permission.RECORD_AUDIO);
            } else if (PermissionRequest.RESOURCE_MIDI_SYSEX.equals(r)) {
                grant.add(r);
            }
        }
        if (grant.isEmpty()) {
            request.deny();
            return;
        }
        String[] resources = grant.toArray(new String[0]);
        if (Build.VERSION.SDK_INT >= 23) {
            // From Android 6 the user is asked once; Android 5 grants these on installation.
            List<String> missing = new ArrayList<>();
            for (String p : needed) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
            if (!missing.isEmpty()) {
                if (pendingMedia != null) pendingMedia.deny();
                pendingMedia = request;
                pendingGrant = resources;
                requestPermissions(missing.toArray(new String[0]), REQ_MEDIA);
                return;
            }
        }
        request.grant(resources);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        boolean all = results.length > 0;
        for (int r : results) all &= r == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_FACE) {
            String options = pendingFaceOptions;
            pendingFaceOptions = null;
            if (options == null) return;
            if (all) faceTracker().start(options);
            else faceStatus("Kein Zugriff auf die Kamera – bitte in den Einstellungen des Geräts für Notenpult erlauben. (Fehler NP-K02)", false);
            return;
        }
        if (requestCode != REQ_MEDIA || pendingMedia == null) return;
        if (all) pendingMedia.grant(pendingGrant);
        else pendingMedia.deny();
        pendingMedia = null;
        pendingGrant = null;
    }

    /** Remotes: volume, media and camera keys turn pages while the viewer wants them (HardwareKeys). */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        String key = hardwareCapture ? HardwareKeys.webKey(event.getKeyCode()) : null;
        if (key == null) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            web.evaluateJavascript("window.__npHardwareKey && window.__npHardwareKey(" + JSONObject.quote(key) + ")", null);
        }
        return true; // the volume stays as it is
    }

    @Override
    public void onBackPressed() {
        // The page closes dialogs and the sheet view itself; otherwise the app goes to the background.
        web.evaluateJavascript("window.__npBack ? window.__npBack() : false", value -> {
            if (!"true".equals(value)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        abortSession();
        lan.execute(this::stopHost);
        lan.shutdown();
        if (face != null) face.destroy();
        if (!webGone) web.destroy();
        super.onDestroy();
    }

    private void applyFullscreen() {
        int flags = 0;
        if (fullscreen) {
            flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    // ---------- requests to https://notenpult.local ----------

    private final class Client extends WebViewClient {
        /**
         * Android 8+: the page's process ran out of memory or crashed (e.g. face detection on an older tablet).
         * Instead of closing the whole app, start the page again; it sees the crash guard and slows down.
         */
        @Override
        @TargetApi(26)
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            Log.w(TAG, "WebView renderer gone (crash: " + detail.didCrash() + ")");
            if (view != web || webGone) return true;
            webGone = true;
            setContentView(new View(MainActivity.this));
            web.destroy();
            recreate();
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (!HOST.equals(url.getHost())) return null; // GitHub (updates) goes to the network
            String path = url.getPath();
            if (path == null || path.equals("/")) path = "/index.html";
            try {
                if (path.startsWith("/library/")) {
                    String name = path.substring("/library/".length());
                    File f = new File(sheetDir, name);
                    if (!SAFE_FILE.matcher(name).matches() || !f.isFile()) return notFound();
                    return respond(name, new FileInputStream(f));
                }
                if (path.contains("..")) return notFound();
                return respond(path, getAssets().open("www" + path));
            } catch (IOException e) {
                return notFound();
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            if (HOST.equals(Uri.parse(url).getHost())) return false;
            openExternal(url);
            return true;
        }
    }

    private static WebResourceResponse respond(String name, InputStream data) {
        String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String mime = MIME.containsKey(ext) ? MIME.get(ext) : "application/octet-stream";
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        String encoding = mime.startsWith("text/") || mime.endsWith("javascript") || mime.endsWith("json") ? "utf-8" : null;
        return new WebResourceResponse(mime, encoding, 200, "OK", headers, data);
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<String, String>(),
                new ByteArrayInputStream(new byte[0]));
    }

    // ---------- bridge: window.NotenpultAndroid ----------

    // ---------- turning pages by face, natively (FaceTracker: front camera + ML Kit) ----------

    private static final int REQ_FACE = 8;

    private FaceTracker faceTracker() {
        if (face == null) {
            face = new FaceTracker(new FaceTracker.Listener() {
                @Override
                public void onStatus(String text, boolean ok) {
                    faceStatus(text, ok);
                }

                @Override
                public void onFrame(JSONObject features, long costMs) {
                    pageJs("window.__npFaceFrame && window.__npFaceFrame(" + (features == null ? "null" : features.toString()) + ", " + costMs + ")");
                }

                @Override
                public void onPreview(String jpegDataUrl, int rotation) {
                    pageJs("window.__npFacePreview && window.__npFacePreview(" + JSONObject.quote(jpegDataUrl) + ", " + rotation + ")");
                }
            }, this::displayDegrees);
        }
        return face;
    }

    private int displayDegrees() {
        switch (getWindowManager().getDefaultDisplay().getRotation()) {
            case Surface.ROTATION_90:
                return 90;
            case Surface.ROTATION_180:
                return 180;
            case Surface.ROTATION_270:
                return 270;
            default:
                return 0;
        }
    }

    private void faceStatus(String text, boolean ok) {
        pageJs("window.__npFaceStatus && window.__npFaceStatus(" + JSONObject.quote(text) + ", " + ok + ")");
    }

    private void startFace(String options) {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingFaceOptions = options;
            requestPermissions(new String[] {Manifest.permission.CAMERA}, REQ_FACE);
            return;
        }
        faceTracker().start(options);
    }

    /** Runs a bit of JavaScript in the page (from any thread). */
    private void pageJs(String js) {
        runOnUiThread(() -> {
            if (!webGone) web.evaluateJavascript(js, null);
        });
    }

    private final class Bridge {
        /** The page asks: is there a native face detection? (face.js uses it instead of MediaPipe.) */
        @JavascriptInterface
        public boolean faceAvailable() {
            return true;
        }

        /** Starts the front camera and ML Kit; options JSON: { gesture, preview, intervalMs }. */
        @JavascriptInterface
        public void faceStart(String options) {
            runOnUiThread(() -> startFace(options));
        }

        @JavascriptInterface
        public void faceStop() {
            runOnUiThread(() -> {
                pendingFaceOptions = null;
                if (face != null) face.stop();
            });
        }

        @JavascriptInterface
        public String loadDb() {
            return readTextOrNull(dbFile);
        }

        @JavascriptInterface
        public boolean saveDb(String text) {
            try {
                writeText(dbFile, text);
                return true;
            } catch (IOException e) {
                Log.e(TAG, "saveDb", e);
                return false;
            }
        }

        @JavascriptInterface
        public String loadAnnotations(String id) {
            return SAFE_ID.matcher(id).matches() ? readTextOrNull(new File(annDir, id + ".json")) : null;
        }

        @JavascriptInterface
        public boolean saveAnnotations(String id, String text) {
            if (!SAFE_ID.matcher(id).matches()) return false;
            try {
                writeText(new File(annDir, id + ".json"), text);
                return true;
            } catch (IOException e) {
                Log.e(TAG, "saveAnnotations", e);
                return false;
            }
        }

        @JavascriptInterface
        public void deleteAnnotations(String id) {
            if (SAFE_ID.matcher(id).matches()) new File(annDir, id + ".json").delete();
        }

        @JavascriptInterface
        public void deleteFiles(String json) {
            try {
                JSONArray names = new JSONArray(json);
                for (int i = 0; i < names.length(); i++) {
                    String name = names.optString(i);
                    if (SAFE_FILE.matcher(name).matches()) new File(sheetDir, name).delete();
                }
            } catch (JSONException e) {
                Log.w(TAG, "deleteFiles", e);
            }
        }

        @JavascriptInterface
        public String info() {
            JSONObject o = new JSONObject();
            try {
                o.put("version", appVersion());
                o.put("platform", "android");
                o.put("packaged", true);
                o.put("dataDir", "Tablet – interner Speicher der App (sichern mit „Alles exportieren“)");
                o.put("android", Build.VERSION.RELEASE);
                o.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            } catch (JSONException ignored) {
                // cannot happen with these values
            }
            return o.toString();
        }

        /** Volume and media keys go to the page (window.__npHardwareKey) instead of the system while on. */
        @JavascriptInterface
        public void setHardwareCapture(boolean on) {
            hardwareCapture = on;
        }

        @JavascriptInterface
        public void keepAwake(final boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        @JavascriptInterface
        public void setFullscreen(final boolean on) {
            runOnUiThread(() -> {
                fullscreen = on;
                applyFullscreen();
            });
        }

        @JavascriptInterface
        public void openUrl(final String url) {
            if (url != null && url.startsWith("https://")) runOnUiThread(() -> openExternal(url));
        }

        /**
         * The latest GitHub release as JSON; answers { ok, status, body }. Not via fetch() in the
         * page: the WebView only knows Android 5's old root certificates (see Net).
         */
        @JavascriptInterface
        public void checkUpdate(final String callback) {
            worker.execute(() -> {
                try {
                    String[] res = Net.getText(RELEASE_API, userAgent(), tls());
                    JSONObject r = new JSONObject();
                    r.put("ok", true);
                    r.put("status", Integer.parseInt(res[0]));
                    r.put("body", res[1]);
                    resolve(callback, r);
                } catch (IOException | GeneralSecurityException | JSONException e) {
                    Log.w(TAG, "checkUpdate", e);
                    resolve(callback, error(networkMessage(e)));
                }
            });
        }

        /** Downloads the new APK (progress: window.__npUpdateProgress) and opens Android's installer. */
        @JavascriptInterface
        public void installUpdate(final String callback, final String url, final String digest) {
            worker.execute(() -> resolve(callback, downloadAndInstall(url, digest)));
        }

        /** PDFs and images from the tablet (Downloads, USB stick, …) → Noten/; answers { records }. */
        @JavascriptInterface
        public void pickFiles(final String callback) {
            runOnUiThread(() -> {
                pickCallback = callback;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, SHEET_TYPES);
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startForResult(i, REQ_PICK, callback);
            });
        }

        @JavascriptInterface
        public void exportPreset(final String callback) {
            runOnUiThread(() -> {
                exportCallback = callback;
                String stamp = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/zip");
                i.putExtra(Intent.EXTRA_TITLE, "Notenpult-Export-" + stamp + ".zip");
                startForResult(i, REQ_EXPORT, callback);
            });
        }

        @JavascriptInterface
        public void importPreset(final String callback) {
            runOnUiThread(() -> {
                importCallback = callback;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*"); // ZIPs come as application/zip, x-zip-compressed or octet-stream
                startForResult(i, REQ_IMPORT, callback);
            });
        }

        // ---------- "Im WLAN teilen" (LanHost/LanClient; on Windows lan/*.js) ----------

        /** Shares this library, read-only, with one receiver at a time; answers { ok, code, port, addresses, name }. */
        @JavascriptInterface
        public void lanHostStart(final String callback) {
            lan.execute(() -> {
                stopHost();
                try {
                    String name = deviceName();
                    LanHost host = new LanHost(dataDir, name, appVersion(), MainActivity.this::lanEvent);
                    int port = host.start(null, Lan.TCP_PORT, Lan.DISCOVERY_PORT);
                    lanHost = host;
                    multicast(true); // otherwise some tablets drop the receivers' broadcasts
                    JSONObject r = new JSONObject();
                    r.put("ok", true);
                    r.put("code", host.code());
                    r.put("port", port);
                    r.put("addresses", new JSONArray(localAddresses()));
                    r.put("name", name);
                    resolve(callback, r);
                } catch (IOException | JSONException e) {
                    Log.w(TAG, "lanHostStart", e);
                    resolve(callback, lanFailure(e));
                }
            });
        }

        @JavascriptInterface
        public void lanHostStop() {
            lan.execute(MainActivity.this::stopHost);
        }

        /** Hosts in the same network; answers { hosts: [{ name, address, port, app, pieces, busy }] }. */
        @JavascriptInterface
        public void lanDiscover(final String callback) {
            lan.execute(() -> {
                List<JSONObject> hosts = LanClient.discover(2500, Lan.DISCOVERY_PORT, LanClient.broadcastTargets());
                JSONObject r = new JSONObject();
                try {
                    r.put("hosts", new JSONArray(hosts));
                } catch (JSONException ignored) {
                    // cannot happen
                }
                resolve(callback, r);
            });
        }

        /** Connects with the code; answers { ok, manifest } or { ok: false, error, message }. */
        @JavascriptInterface
        public void lanConnect(final String callback, final String address, final String port, final String code) {
            lan.execute(() -> {
                abortSession();
                LanClient.Session s = null;
                try {
                    s = LanClient.connect(address, Integer.parseInt(port), code, deviceName(), 5000);
                    JSONObject manifest = s.manifest();
                    lanSession = s;
                    JSONObject r = new JSONObject();
                    r.put("ok", true);
                    r.put("manifest", manifest);
                    resolve(callback, r);
                } catch (IOException | JSONException | NumberFormatException e) {
                    Log.w(TAG, "lanConnect", e);
                    if (s != null) s.abort();
                    resolve(callback, lanFailure(e));
                }
            });
        }

        /** Sheet files on this tablet, { name: size }. */
        @JavascriptInterface
        public String lanLocalFiles() {
            JSONObject o = new JSONObject();
            File[] files = sheetDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    try {
                        if (f.isFile() && SAFE_FILE.matcher(f.getName()).matches()) o.put(f.getName(), f.length());
                    } catch (JSONException ignored) {
                        // cannot happen
                    }
                }
            }
            return o.toString();
        }

        /** Loads the missing sheet files into Noten/ (progress: window.__npLanEvent). */
        @JavascriptInterface
        public void lanDownload(final String callback, final String namesJson) {
            lan.execute(() -> {
                LanClient.Session s = lanSession;
                if (s == null) {
                    resolve(callback, lanFailure(new Lan.LanException("closed")));
                    return;
                }
                final long[] last = {0};
                try {
                    JSONArray list = new JSONArray(namesJson);
                    List<String> names = new ArrayList<>();
                    for (int i = 0; i < list.length(); i++) names.add(list.getString(i));
                    lanDownloading = true;
                    s.download(names, sheetDir, (file, files, bytes) -> {
                        long now = SystemClock.uptimeMillis();
                        if (file < files && now - last[0] < 150) return; // the page needs no more than that
                        last[0] = now;
                        lanEvent(Lan.json("type", "download", "file", file, "files", files, "bytes", bytes));
                    });
                    resolve(callback, Lan.json("ok", true));
                } catch (IOException | JSONException e) {
                    Log.w(TAG, "lanDownload", e);
                    if (lanSession == s) lanSession = null;
                    s.abort();
                    resolve(callback, lanFailure(e));
                } finally {
                    lanDownloading = false;
                }
            });
        }

        /** Writes the new library (put together by renderer/js/lan-plan.js) and ends the session. */
        @JavascriptInterface
        public void lanFinish(final String callback, final String payloadJson) {
            lan.execute(() -> {
                try {
                    JSONObject p = new JSONObject(payloadJson);
                    JSONArray list = p.optJSONArray("keep");
                    List<String> keep = new ArrayList<>();
                    for (int i = 0; list != null && i < list.length(); i++) keep.add(list.getString(i));
                    JSONObject ann = p.optJSONObject("ann");
                    LanApply.apply(dataDir, p.getString("db"), ann != null ? ann : new JSONObject(), keep, "mirror".equals(p.optString("mode")));
                    LanClient.Session s = lanSession;
                    lanSession = null;
                    if (s != null) s.close(true);
                    resolve(callback, Lan.json("ok", true));
                } catch (IOException | JSONException e) {
                    Log.e(TAG, "lanFinish", e);
                    resolve(callback, lanFailure(e));
                }
            });
        }

        @JavascriptInterface
        public void lanCancel() {
            final LanClient.Session s = lanSession;
            lanSession = null;
            if (s == null) return;
            if (lanDownloading) s.abort(); // the download thread notices and gives up
            else lan.execute(() -> s.close(false));
        }
    }

    private void startForResult(Intent intent, int request, String callback) {
        try {
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            resolve(callback, error("Auf diesem Gerät gibt es keine Dateiauswahl."));
        }
    }

    @Override
    protected void onActivityResult(int request, int result, final Intent data) {
        super.onActivityResult(request, result, data);
        final boolean ok = result == RESULT_OK && data != null;
        if (request == REQ_PICK) {
            final String cb = pickCallback;
            pickCallback = null;
            if (cb == null) return;
            final List<Uri> uris = new ArrayList<>();
            if (ok && data.getClipData() != null) {
                ClipData clip = data.getClipData();
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (ok && data.getData() != null) {
                uris.add(data.getData());
            }
            worker.execute(() -> resolve(cb, importSheets(uris)));
        } else if (request == REQ_EXPORT) {
            final String cb = exportCallback;
            exportCallback = null;
            if (cb == null) return;
            if (!ok || data.getData() == null) resolve(cb, canceled());
            else worker.execute(() -> resolve(cb, exportTo(data.getData())));
        } else if (request == REQ_IMPORT) {
            final String cb = importCallback;
            importCallback = null;
            if (cb == null) return;
            if (!ok || data.getData() == null) resolve(cb, canceled());
            else worker.execute(() -> resolve(cb, importFrom(data.getData())));
        }
    }

    private void resolve(String callback, JSONObject result) {
        final String js = "window.__npResolve && window.__npResolve(" + JSONObject.quote(callback) + ","
                + JSONObject.quote(result.toString()) + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    // ---------- import of single sheets ----------

    private JSONObject importSheets(List<Uri> uris) {
        JSONArray records = new JSONArray();
        for (Uri uri : uris) {
            String display = displayName(uri);
            String ext = extensionOf(display, getContentResolver().getType(uri));
            JSONObject r = new JSONObject();
            try {
                String base = display.contains(".") ? display.substring(0, display.lastIndexOf('.')) : display;
                if (ext == null) {
                    r.put("error", "Nur PDF, JPG, PNG und WebP werden unterstützt.");
                    r.put("name", display);
                    records.put(r);
                    continue;
                }
                String file = newFileName() + ext;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(new File(sheetDir, file))) {
                    if (in == null) throw new IOException("Datei lässt sich nicht öffnen.");
                    Preset.copy(in, out);
                }
                r.put("file", file);
                r.put("name", base);
                r.put("ext", ext);
            } catch (IOException | JSONException | SecurityException e) {
                try {
                    r.put("error", String.valueOf(e.getMessage()));
                    r.put("name", display);
                } catch (JSONException ignored) {
                    // cannot happen
                }
            }
            records.put(r);
        }
        JSONObject o = new JSONObject();
        try {
            o.put("records", records);
        } catch (JSONException ignored) {
            // cannot happen
        }
        return o;
    }

    private static String extensionOf(String name, String mime) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : new String[]{".pdf", ".jpg", ".jpeg", ".png", ".webp"}) {
            if (lower.endsWith(ext)) return ext;
        }
        if ("application/pdf".equals(mime)) return ".pdf";
        if ("image/jpeg".equals(mime)) return ".jpg";
        if ("image/png".equals(mime)) return ".png";
        if ("image/webp".equals(mime)) return ".webp";
        return null;
    }

    private String newFileName() {
        byte[] b = new byte[8];
        random.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }

    // ---------- "Alles exportieren / importieren" ----------

    private JSONObject exportTo(Uri uri) {
        try {
            String dbText = readTextOrNull(dbFile);
            if (dbText == null) {
                deleteDocument(uri);
                return error("Es gibt noch nichts zu exportieren.");
            }
            String[] sheets = sheetDir.list();
            JSONObject counts = countsOf(dbText);
            counts.put("files", sheets == null ? 0 : sheets.length);
            JSONObject manifest = new JSONObject();
            manifest.put("format", "notenpult-preset");
            manifest.put("formatVersion", 1);
            manifest.put("appVersion", appVersion());
            manifest.put("platform", "android");
            SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
            iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            manifest.put("exportedAt", iso.format(new Date()));
            manifest.put("counts", counts);
            long size;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("Ziel lässt sich nicht beschreiben.");
                size = Preset.export(dataDir, manifest.toString(2), out);
            }
            JSONObject r = new JSONObject();
            r.put("ok", true);
            r.put("name", displayName(uri));
            r.put("size", size);
            r.put("counts", counts);
            return r;
        } catch (IOException | JSONException | SecurityException e) {
            Log.e(TAG, "export", e);
            deleteDocument(uri);
            return error(e.getMessage());
        }
    }

    private JSONObject importFrom(Uri uri) {
        File zip = new File(getCacheDir(), "import.zip");
        final JSONObject[] counts = {new JSONObject()};
        final String[] from = {""};
        try {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(zip)) {
                if (in == null) throw new IOException("Datei lässt sich nicht öffnen.");
                Preset.copy(in, out);
            }
            Preset.importZip(zip, root, DATA, (manifestFile, db) -> {
                JSONObject manifest;
                try {
                    manifest = new JSONObject(readText(manifestFile));
                } catch (JSONException e) {
                    throw new Preset.Failure(Preset.NOT_AN_EXPORT);
                }
                if (!"notenpult-preset".equals(manifest.optString("format"))) throw new Preset.Failure(Preset.NOT_AN_EXPORT);
                if (manifest.optInt("formatVersion", 1) > 1) {
                    throw new Preset.Failure("Die Datei stammt aus einer neueren Notenpult-Version – bitte zuerst Notenpult aktualisieren.");
                }
                String dbText = readText(db);
                try {
                    new JSONObject(dbText);
                } catch (JSONException e) {
                    throw new Preset.Failure(Preset.BROKEN);
                }
                JSONObject c = manifest.optJSONObject("counts");
                counts[0] = c != null ? c : countsOf(dbText);
                from[0] = manifest.optString("platform");
            });
            JSONObject r = new JSONObject();
            r.put("ok", true);
            r.put("counts", counts[0]);
            r.put("from", from[0]);
            return r;
        } catch (Preset.Failure e) {
            return error(e.getMessage());
        } catch (IOException | JSONException | SecurityException e) {
            Log.e(TAG, "import", e);
            return error("Import nicht möglich: " + e.getMessage());
        } finally {
            zip.delete();
        }
    }

    private static JSONObject countsOf(String dbText) {
        JSONObject c = new JSONObject();
        try {
            JSONObject db = new JSONObject(dbText);
            JSONArray pieces = db.optJSONArray("pieces");
            JSONArray setlists = db.optJSONArray("setlists");
            c.put("pieces", pieces == null ? 0 : pieces.length());
            c.put("setlists", setlists == null ? 0 : setlists.length());
        } catch (JSONException ignored) {
            // counts are only for the message
        }
        return c;
    }

    // ---------- "Im WLAN teilen" ----------

    private void lanEvent(JSONObject e) {
        final String js = "window.__npLanEvent && window.__npLanEvent(" + e + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private void stopHost() {
        if (lanHost != null) lanHost.stop();
        lanHost = null;
        multicast(false);
    }

    private void abortSession() {
        LanClient.Session s = lanSession;
        lanSession = null;
        if (s != null) s.abort();
    }

    private void multicast(boolean on) {
        try {
            if (on && multicast == null) {
                WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wifi == null) return;
                multicast = wifi.createMulticastLock("notenpult-lan");
                multicast.setReferenceCounted(false);
                multicast.acquire();
            } else if (!on && multicast != null) {
                multicast.release();
                multicast = null;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "multicast", e); // the search may miss this tablet, the address on screen still works
        }
    }

    /** The name other devices see: the one set in Android's settings, else the model. */
    private String deviceName() {
        String name = null;
        try {
            if (Build.VERSION.SDK_INT >= 25) name = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
            if (name == null || name.trim().isEmpty()) name = Settings.Secure.getString(getContentResolver(), "bluetooth_name");
        } catch (RuntimeException e) {
            name = null; // newer Android versions keep the Bluetooth name to themselves
        }
        return name == null || name.trim().isEmpty() ? Build.MODEL : name.trim();
    }

    /** IPv4 addresses of this tablet, the local network ones (WLAN, hotspot) first. */
    private static List<String> localAddresses() {
        List<String> local = new ArrayList<>();
        List<String> other = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : all == null ? Collections.<NetworkInterface>emptyList() : Collections.list(all)) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    (a.isSiteLocalAddress() ? local : other).add(a.getHostAddress());
                }
            }
        } catch (SocketException e) {
            Log.w(TAG, "localAddresses", e);
        }
        local.addAll(other);
        return local;
    }

    private static JSONObject lanFailure(Exception e) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", false);
            o.put("error", e instanceof Lan.LanException ? ((Lan.LanException) e).code : "error");
            o.put("message", e.getMessage() != null ? e.getMessage() : e.toString());
        } catch (JSONException ignored) {
            // cannot happen
        }
        return o;
    }

    // ---------- updates ----------

    private synchronized SSLSocketFactory tls() throws IOException, GeneralSecurityException {
        if (tls == null) {
            try (InputStream in = getAssets().open("cacerts.pem")) {
                tls = Net.socketFactory(Net.readPem(in), true);
            }
        }
        return tls;
    }

    private String userAgent() {
        return "Notenpult-Android/" + appVersion();
    }

    private JSONObject downloadAndInstall(String url, String digest) {
        if (url == null || !url.startsWith(DOWNLOAD_PREFIX)) return error("Unerwartete Download-Adresse.");
        File apk = ApkProvider.updateFile(this);
        try {
            Net.download(url, apk, digest, userAgent(), tls(), this::progress);
            PackageInfo info = getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
            if (info == null || !getPackageName().equals(info.packageName)) {
                apk.delete();
                return error("Die geladene Datei ist keine Notenpult-App.");
            }
            final Intent install = new Intent(Intent.ACTION_VIEW);
            if (Build.VERSION.SDK_INT >= 24) {
                install.setDataAndType(ApkProvider.uri(), ApkProvider.MIME);
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                apk.setReadable(true, false); // the installer runs as another user
                install.setDataAndType(Uri.fromFile(apk), ApkProvider.MIME);
            }
            install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            runOnUiThread(() -> {
                try {
                    startActivity(install);
                } catch (ActivityNotFoundException e) {
                    Log.w(TAG, "no installer", e);
                }
            });
            JSONObject r = new JSONObject();
            r.put("ok", true);
            r.put("opened", true);
            return r;
        } catch (IOException | GeneralSecurityException | JSONException e) {
            Log.w(TAG, "installUpdate", e);
            return error(networkMessage(e));
        }
    }

    private void progress(long received, long total) {
        final String js = "window.__npUpdateProgress && window.__npUpdateProgress({phase:'download',received:"
                + received + ",total:" + total + "})";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private static String networkMessage(Exception e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof CertificateExpiredException || t instanceof CertificateNotYetValidException) {
                return "Sichere Verbindung abgelehnt – stimmen Datum und Uhrzeit des Tablets?";
            }
            if (t instanceof UnknownHostException) return "Keine Internetverbindung – später noch einmal versuchen.";
            if (t instanceof SocketTimeoutException) return "GitHub antwortet nicht – später noch einmal versuchen.";
        }
        if (e instanceof SSLException) return "Sichere Verbindung zu GitHub fehlgeschlagen: " + e.getMessage();
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    // ---------- helpers ----------

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private void openExternal(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "no browser for " + url);
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "displayName", e);
        }
        String last = uri.getLastPathSegment();
        return last != null ? last.substring(last.lastIndexOf('/') + 1) : "Datei";
    }

    private void deleteDocument(Uri uri) {
        try {
            DocumentsContract.deleteDocument(getContentResolver(), uri);
        } catch (RuntimeException | java.io.FileNotFoundException e) {
            Log.w(TAG, "deleteDocument", e);
        }
    }

    private static JSONObject canceled() {
        JSONObject o = new JSONObject();
        try {
            o.put("canceled", true);
        } catch (JSONException ignored) {
            // cannot happen
        }
        return o;
    }

    private static JSONObject error(String message) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", false);
            o.put("error", message == null ? "unbekannter Fehler" : message);
        } catch (JSONException ignored) {
            // cannot happen
        }
        return o;
    }

    private static String readText(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.max(16, f.length()));
            Preset.copy(in, out);
            return out.toString("UTF-8");
        }
    }

    private static String readTextOrNull(File f) {
        try {
            return f.isFile() ? readText(f) : null;
        } catch (IOException e) {
            Log.e(TAG, "read " + f, e);
            return null;
        }
    }

    /** Write to a temporary file first, then rename – a crash never leaves a half-written file. */
    private static synchronized void writeText(File f, String text) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Ordner fehlt: " + parent);
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes("UTF-8"));
            out.getFD().sync();
        }
        if (!tmp.renameTo(f)) throw new IOException("Speichern fehlgeschlagen: " + f.getName());
    }
}
