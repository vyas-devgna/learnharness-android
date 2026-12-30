package ai.learnharness.android;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.speech.SpeechRecognizer;
import android.webkit.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.*;

public class MainActivity extends Activity {
    private WebView web;
    private TextView status;
    private FrameLayout root;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueCallback<Uri[]> fileCallback;
    private WebMessagePort exportPort;
    private PermissionRequest audioRequest;
    private String exportPath;
    private int exportPickerRequest;
    private String loadedToken;
    private String launchPath;
    private String sharedText;
    private Uri sharedPdf;
    private AndroidSpeech speech;
    private AndroidAutoBackup automaticBackup;
    private String backupPassword;
    private String pendingDictation;
    private String dictationLanguage;
    private final Runnable runtimeListener = this::showRuntimeState;
    private final Runnable checkBackup = () -> automaticBackup.runIfDue(false);
    private static final int MAX_EXPORT = 25 * 1024 * 1024;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            exportPath = state.getString("exportPath");
            exportPickerRequest = state.getInt("exportPickerRequest");
            launchPath = state.getString("launchPath");
            sharedText = state.getString("sharedText");
        }
        else acceptLaunch(getIntent());
        pruneStagedExports();
        speech = new AndroidSpeech(this, (id, stateName, value) -> speechEvent("lh-android-reading", id, stateName, value),
            (id, stateName, value) -> speechEvent("lh-android-dictation", id, stateName, value));
        automaticBackup = new AndroidAutoBackup(getApplicationContext(), message -> runOnUiThread(() -> backupEvent(message)));
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(20, 20, 20));
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(Color.rgb(20, 20, 20));
            getWindow().setNavigationBarColor(Color.rgb(20, 20, 20));
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        WindowInsetsController insetsController = getWindow().getInsetsController();
        if (insetsController != null) {
            int lightFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            insetsController.setSystemBarsAppearance(0, lightFlags);
        }
        status = new TextView(this);
        status.setText("Starting LearnHarness…\n\nThe first launch unpacks the app on your phone.");
        status.setTextColor(Color.rgb(230, 230, 230));
        status.setBackgroundColor(Color.rgb(20, 20, 20));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setGravity(Gravity.CENTER);
        status.setPadding(32, 32, 32, 32);
        root.addView(status, new FrameLayout.LayoutParams(-1, -1));
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> {
            if (web == null) { moveTaskToBack(true); return; }
            WebView active = web;
            active.evaluateJavascript("(() => { const layer = [...document.querySelectorAll('[data-lh-menu], [role=dialog], [role=menu], [data-testid=cheat-sheet], [data-testid=mermaid-overlay], [data-testid=plan-popup], [data-testid=chain-table-overlay], [data-testid=session-find]')].filter(e=>e.getBoundingClientRect().width>0).at(-1); if(layer) { layer.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true})); return true; } const sidebar = document.querySelector('.lh-sidebar'); if(sidebar?.getAttribute('aria-hidden') === 'false') { sidebar.querySelector('[aria-label=\"Close sidebar\"]')?.click(); return true; } return false; })()", consumed -> {
                if (active == web && !"true".equals(consumed)) { if (active.canGoBack()) active.goBack(); else moveTaskToBack(true); }
            });
        });
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        acceptLaunch(intent);
        if (web != null && RuntimeService.ready && loadedToken != null) {
            confirmSharedPdf();
            String currentUrl = web.getUrl();
            if (sharedText != null && currentUrl != null && "/chat/new".equals(Uri.parse(currentUrl).getPath())) {
                launchPath = null;
                deliverSharedText(web);
            } else if (launchPath != null && currentUrl != null && local(Uri.parse(currentUrl))) {
                web.loadUrl(destination(currentUrl, RuntimeService.origin));
            }
        }
    }

    private void acceptLaunch(Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action) && "application/pdf".equals(intent.getType())) {
            try {
                Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
                if (stream != null && ContentResolver.SCHEME_CONTENT.equals(stream.getScheme())) sharedPdf = stream;
            } catch (RuntimeException ignored) { }
        } else if (Intent.ACTION_SEND.equals(action) && "text/plain".equals(intent.getType())) {
            CharSequence incoming;
            try { incoming = intent.getCharSequenceExtra(Intent.EXTRA_TEXT); }
            catch (RuntimeException error) { return; }
            if (incoming == null) return;
            if (incoming.length() > 8000) {
                Toast.makeText(this, R.string.share_text_too_long, Toast.LENGTH_LONG).show();
                return;
            }
            if (incoming.toString().isBlank()) return;
            sharedText = incoming.toString();
            launchPath = "/chat/new";
        } else if ((BuildConfig.APPLICATION_ID + ".NEW_LESSON").equals(action)) {
            launchPath = "/chat/new";
        } else if ((BuildConfig.APPLICATION_ID + ".PRACTICE").equals(action)) {
            launchPath = "/chat/new?mode=practice";
        } else if ((BuildConfig.APPLICATION_ID + ".GRAPH").equals(action)) {
            launchPath = "/";
        } else if ((BuildConfig.APPLICATION_ID + ".RESUME").equals(action)) {
            launchPath = "/chat/resume";
        }
    }

    private void confirmSharedPdf() {
        if (sharedPdf == null || !RuntimeService.ready) return;
        Uri pdf = sharedPdf;
        sharedPdf = null;
        new AlertDialog.Builder(this).setTitle(R.string.share_pdf_title)
            .setMessage(R.string.share_pdf_explanation).setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.share_pdf_import, (dialog, button) -> {
                String origin = RuntimeService.origin;
                String token = RuntimeService.token;
                Toast.makeText(this, R.string.share_pdf_working, Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    int message = R.string.share_pdf_error;
                    try {
                        if (RuntimeService.ready && token != null) {
                            SharedPdfImport.importPdf(getContentResolver(), pdf, origin, token);
                            message = R.string.share_pdf_done;
                        }
                    } catch (Exception ignored) { }
                    int result = message;
                    runOnUiThread(() -> Toast.makeText(this, result, Toast.LENGTH_LONG).show());
                }, "learnharness-shared-pdf").start();
            }).show();
    }

    private String destination(String currentUrl, String origin) {
        if (launchPath != null) {
            String next = origin + launchPath;
            launchPath = null;
            return next;
        }
        return currentUrl != null && local(Uri.parse(currentUrl)) ? currentUrl : origin;
    }

    private void deliverSharedText(WebView view) {
        String text = sharedText;
        if (text == null) return;
        view.evaluateJavascript("(() => { if(location.pathname !== '/chat/new') return false; sessionStorage.setItem('lh-android-share', "
            + JSONObject.quote(text) + "); window.dispatchEvent(new Event('lh-android-share')); return true; })()", result -> {
            if ("true".equals(result) && text.equals(sharedText)) sharedText = null;
        });
    }

    @Override protected void onResume() {
        super.onResume();
        RuntimeService.cancelIdleStop();
        RuntimeService.stateListener = runtimeListener;
        if (RuntimeService.ready) {
            showRuntimeState();
            handler.postDelayed(checkBackup, 3000);
        }
        else startRuntime();
    }

    @Override protected void onStop() {
        super.onStop();
        if (RuntimeService.stateListener == runtimeListener) RuntimeService.stateListener = null;
        handler.removeCallbacks(checkBackup);
        speech.stopReading();
        if (pendingDictation == null) speech.cancelListening();
        RuntimeService.requestIdleStop();
    }

    private void startRuntime() {
        status.setOnClickListener(null);
        status.setText(web == null ? "Starting LearnHarness…\n\nThe first launch unpacks the app on your phone." : "Restarting LearnHarness…");
        status.setVisibility(View.VISIBLE);
        startForegroundService(new Intent(this, RuntimeService.class));
    }

    private void showRuntimeState() {
        if (isFinishing() || isDestroyed()) return;
        if (RuntimeService.failure != null) {
            loadedToken = null;
            status.setText("LearnHarness could not start.\n\n" + RuntimeService.failure + "\n\nTap to retry.");
            status.setVisibility(View.VISIBLE);
            status.setOnClickListener(view -> startRuntime());
        } else if (RuntimeService.ready && !java.util.Objects.equals(RuntimeService.token, loadedToken)) {
            if (web == null) createWebView();
            WebView active = web;
            String currentUrl = active.getUrl();
            String origin = RuntimeService.origin;
            String token = RuntimeService.token;
            loadedToken = token;
            CookieManager.getInstance().setCookie(origin, "lh_android=" + token + "; Path=/; HttpOnly; SameSite=Strict", saved -> {
                if (active != web || !RuntimeService.ready || !token.equals(RuntimeService.token)) return;
                if (!Boolean.TRUE.equals(saved)) {
                    loadedToken = null;
                    status.setText("The local session could not open. Tap to retry.");
                    status.setVisibility(View.VISIBLE);
                    status.setOnClickListener(view -> showRuntimeState());
                    return;
                }
                active.loadUrl(destination(currentUrl, origin));
            });
        }
    }

    private boolean local(Uri uri) {
        return RuntimeService.origin != null && "http".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost())
            && uri.getPort() == Uri.parse(RuntimeService.origin).getPort();
    }

    private void external(Uri uri) {
        if (!"https".equals(uri.getScheme()) && !"mailto".equals(uri.getScheme())) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
        catch (ActivityNotFoundException error) { Toast.makeText(this, "No app can open this link", Toast.LENGTH_LONG).show(); }
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void createWebView() {
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(20, 20, 20));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUserAgentString(settings.getUserAgentString() + " LearnHarnessAndroid");
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                if (local(request.getUrl())) return false;
                external(request.getUrl());
                return true;
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (!local(Uri.parse(url))) return;
                status.setVisibility(View.GONE);
                status.setOnClickListener(null);
                handler.removeCallbacks(checkBackup);
                handler.postDelayed(checkBackup, 3000);
                confirmSharedPdf();
                if ("/chat/new".equals(Uri.parse(url).getPath())) deliverSharedText(view);
                // The message port is delivered only to the app's main frame, never demo iframes.
                if (exportPort != null) exportPort.close();
                WebMessagePort[] ports = view.createWebMessageChannel();
                exportPort = ports[0];
                ports[0].setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                    @Override public void onMessage(WebMessagePort port, WebMessage message) {
                        try {
                            if (message.getData() == null || message.getData().length() > MAX_EXPORT) return;
                            JSONObject payload = new JSONObject(message.getData());
                            if (payload.has("command")) {
                                if (port == exportPort && view == web && view.getUrl() != null && local(Uri.parse(view.getUrl()))) nativeCommand(payload);
                                return;
                            }
                            saveDocument(payload.getString("name"), payload.getString("mime"), payload.getString("text").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        } catch (JSONException error) { Toast.makeText(MainActivity.this, "Cannot export this file", Toast.LENGTH_LONG).show(); }
                    }
                });
                String nonce = java.util.UUID.randomUUID().toString();
                boolean dictationAvailable = SpeechRecognizer.isOnDeviceRecognitionAvailable(MainActivity.this);
                view.evaluateJavascript("window.addEventListener('message', function receive(e) { if(e.data !== " + JSONObject.quote(nonce) + " || !e.ports[0]) return; window.removeEventListener('message', receive); const port=e.ports[0]; window.lhAndroidSaveText=(name,text,mime)=>port.postMessage(JSON.stringify({name,text,mime})); window.lhAndroidCommand=(command,id,value)=>port.postMessage(JSON.stringify({command,id,value})); window.lhAndroidOnDeviceDictation=" + dictationAvailable + "; window.dispatchEvent(new Event('lh-android-bridge')); });", ignored ->
                    view.postWebMessage(new WebMessage(nonce, new WebMessagePort[]{ports[1]}), Uri.parse(RuntimeService.origin)));
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                speech.stopReading();
                speech.cancelListening();
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    status.setVisibility(View.VISIBLE);
                    status.setText("The local page could not load. Tap to retry.");
                    status.setOnClickListener(v -> {
                        if (RuntimeService.ready) web.reload();
                        else startRuntime();
                    });
                }
            }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (isFinishing() || isDestroyed()) return true;
                recoverRenderer();
                return true;
            }
        });
        web.setDownloadListener((url, userAgent, disposition, mime, length) -> {
            if (!local(Uri.parse(url))) return;
            new Thread(() -> {
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setRequestProperty("Cookie", CookieManager.getInstance().getCookie(RuntimeService.origin));
                    connection.setInstanceFollowRedirects(false);
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(30000);
                    if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > MAX_EXPORT) throw new IOException("Cannot download this file");
                    byte[] bytes;
                    try (InputStream input = connection.getInputStream()) { bytes = input.readNBytes(MAX_EXPORT + 1); }
                    String name = URLUtil.guessFileName(url, disposition, mime);
                    runOnUiThread(() -> saveDocument(name, mime, bytes));
                } catch (IOException error) { runOnUiThread(() -> Toast.makeText(this, "Export failed. Try again.", Toast.LENGTH_LONG).show()); }
                finally { if (connection != null) connection.disconnect(); }
            }, "learnharness-export").start();
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try { startActivityForResult(intent, 1); } catch (ActivityNotFoundException error) { fileCallback.onReceiveValue(null); fileCallback = null; }
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest request) {
                if (!local(request.getOrigin()) || !java.util.Arrays.equals(request.getResources(), new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE})) { request.deny(); return; }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else { audioRequest = request; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2); }
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest request) { if (audioRequest == request) audioRequest = null; }
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean gesture, Message result) {
                if (!gesture) return false;
                WebView popup = new WebView(MainActivity.this);
                popup.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView child, WebResourceRequest request) {
                        if (local(request.getUrl()) || "about".equals(request.getUrl().getScheme())) return false;
                        external(request.getUrl());
                        handler.post(child::destroy);
                        return true;
                    }
                });
                ((WebView.WebViewTransport) result.obj).setWebView(popup);
                result.sendToTarget();
                return true;
            }
        });
        root.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code == 2 && audioRequest != null) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) audioRequest.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else audioRequest.deny();
            audioRequest = null;
        }
        if (code == 4 && pendingDictation != null) {
            String id = pendingDictation;
            pendingDictation = null;
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) speech.listen(id, dictationLanguage);
            else speechEvent("lh-android-dictation", id, "error", "Microphone permission denied");
        }
    }

    private void nativeCommand(JSONObject payload) {
        String command = payload.optString("command");
        if (command.startsWith("backup-")) {
            backupCommand(command, payload.optString("value"));
            return;
        }
        if (command.equals("answer-haptic")) {
            web.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            return;
        }
        String id = payload.optString("id");
        if (!id.matches("[a-f0-9-]{36}")) return;
        String value = payload.optString("value");
        switch (command) {
            case "read":
                if (!value.isBlank() && value.length() <= 40000) speech.read(id, value);
                break;
            case "read-stop":
                speech.stopReading(id);
                break;
            case "dictate":
                if (!value.matches("[a-zA-Z0-9-]{1,24}")) return;
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) speech.listen(id, value);
                else {
                    pendingDictation = id;
                    dictationLanguage = value;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 4);
                }
                break;
            case "dictate-stop":
                speech.stopListening(id);
                break;
            case "dictate-cancel":
                if (id.equals(pendingDictation)) pendingDictation = null;
                speech.cancelListening(id);
                break;
        }
    }

    private void speechEvent(String event, String id, String state, String value) {
        if (web == null) return;
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent(" + JSONObject.quote(event)
            + ", {detail:{id:" + JSONObject.quote(id) + ",state:" + JSONObject.quote(state) + ",value:"
            + JSONObject.quote(value) + "}}))", null);
    }

    private void backupCommand(String command, String value) {
        switch (command) {
            case "backup-status":
                backupEvent(automaticBackup.summary());
                break;
            case "backup-disable":
                automaticBackup.disable();
                backupEvent(automaticBackup.summary());
                break;
            case "backup-run":
                if (automaticBackup.enabled()) {
                    backupEvent("Saving encrypted backup…");
                    automaticBackup.runIfDue(true);
                }
                break;
            case "backup-enable":
                if (value.length() < 12 || value.length() > 1024 || backupPassword != null) return;
                backupPassword = value;
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(picker, 5); }
                catch (ActivityNotFoundException error) {
                    backupPassword = null;
                    backupEvent("No Android folder picker is available.");
                }
                break;
        }
    }

    private void backupEvent(String message) {
        if (web == null || isDestroyed()) return;
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent('lh-android-backup', {detail:{enabled:"
            + automaticBackup.enabled() + ",message:" + JSONObject.quote(message) + "}}))", null);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 5) {
            String password = backupPassword;
            backupPassword = null;
            if (result == RESULT_OK && password != null && data != null && data.getData() != null) {
                try {
                    automaticBackup.enable(data.getData(), password, data.getFlags());
                    backupEvent(automaticBackup.summary());
                    automaticBackup.runIfDue(true);
                } catch (Exception error) { backupEvent("Could not use this folder. Choose a writable folder and try again."); }
            } else backupEvent(automaticBackup.summary());
            return;
        }
        if (code == 1 && fileCallback != null) { fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data)); fileCallback = null; }
        if (code == exportPickerRequest && code == 3) {
            File staged = exportPath == null ? null : new File(exportPath);
            exportPath = null;
            exportPickerRequest = 0;
            if (result == RESULT_OK && data != null && data.getData() != null && staged != null && staged.isFile()) {
                Uri destination = data.getData();
                new Thread(() -> {
                    try (InputStream input = new FileInputStream(staged); OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                        if (output == null) throw new IOException("No destination");
                        input.transferTo(output);
                        runOnUiThread(() -> Toast.makeText(this, "File saved", Toast.LENGTH_SHORT).show());
                    } catch (IOException error) { runOnUiThread(() -> Toast.makeText(this, "Could not save the file. Try exporting again.", Toast.LENGTH_LONG).show()); }
                    finally { staged.delete(); }
                }, "learnharness-save").start();
            } else if (staged != null) staged.delete();
        }
    }

    private void saveDocument(String name, String mime, byte[] bytes) {
        if (isFinishing() || isDestroyed() || exportPath != null) return;
        if (bytes.length > MAX_EXPORT) { Toast.makeText(this, "Exports are limited to 25 MB", Toast.LENGTH_LONG).show(); return; }
        File staged;
        try {
            staged = File.createTempFile("learnharness-export-", ".tmp", getCacheDir());
            try (OutputStream output = new FileOutputStream(staged)) { output.write(bytes); }
        } catch (IOException error) { Toast.makeText(this, "Could not prepare the export. Check free storage and try again.", Toast.LENGTH_LONG).show(); return; }
        exportPath = staged.getAbsolutePath();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime == null || !mime.contains("/") ? "application/octet-stream" : mime)
            .putExtra(Intent.EXTRA_TITLE, name.replaceAll("[/\\\\\\p{Cntrl}]", "_").substring(0, Math.min(128, name.length())));
        exportPickerRequest = 3;
        try { startActivityForResult(intent, 3); }
        catch (ActivityNotFoundException error) { staged.delete(); exportPath = null; exportPickerRequest = 0; Toast.makeText(this, "No document app is installed", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("exportPath", exportPath);
        state.putInt("exportPickerRequest", exportPickerRequest);
        state.putString("launchPath", launchPath);
        state.putString("sharedText", sharedText);
        super.onSaveInstanceState(state);
    }

    private void recoverRenderer() {
        speech.stopReading();
        speech.cancelListening();
        if (fileCallback != null) { fileCallback.onReceiveValue(null); fileCallback = null; }
        if (audioRequest != null) { audioRequest.deny(); audioRequest = null; }
        if (exportPort != null) { exportPort.close(); exportPort = null; }
        if (web != null) { root.removeView(web); web.destroy(); web = null; }
        loadedToken = null;
        status.setText("LearnHarness is restoring this screen…");
        status.setVisibility(View.VISIBLE);
        if (RuntimeService.ready) showRuntimeState();
        else startRuntime();
    }

    private void pruneStagedExports() {
        File[] files = getCacheDir().listFiles((dir, name) -> name.startsWith("learnharness-export-"));
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000;
        for (File file : files) if (!file.getAbsolutePath().equals(exportPath) && file.lastModified() < cutoff) file.delete();
    }

    @Override protected void onDestroy() {
        if (RuntimeService.stateListener == runtimeListener) RuntimeService.stateListener = null;
        handler.removeCallbacksAndMessages(null);
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (audioRequest != null) audioRequest.deny();
        if (exportPort != null) exportPort.close();
        speech.close();
        if (web != null) { root.removeView(web); web.destroy(); }
        super.onDestroy();
    }
}
