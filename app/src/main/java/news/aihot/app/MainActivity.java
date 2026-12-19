package news.aihot.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URISyntaxException;
import java.util.Locale;

/**
 * The whole Android shell: one full-bleed WebView for aihot.news plus the platform layer the
 * website cannot provide by itself — system-bar insets, theme synchronisation, predictive back,
 * pull-to-refresh, downloads, file uploads and external-link routing.
 *
 * <p>Layout is the website's job. The site renders a phone shell up to 960 CSS px and a desktop
 * shell (left sidebar) above that, so the same Activity covers phones, tablets, foldables and
 * split-screen windows simply by giving the WebView its true width and height.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://aihot.news/";
    private static final String INTERNAL_HOST = "aihot.news";
    private static final String UA_SUFFIX = " AIHotApp/1.0.0";
    private static final long EXIT_WINDOW_MS = 900L;
    private static final long RESTORE_HOOK_DELAY_MS = 700L;

    private FrameLayout root;
    private PullToRefreshLayout refresh;
    private WebView web;
    private View errorPanel;
    private TextView errorTitle;
    private TextView errorMessage;

    private ThemeController theme;
    private ShellBridge bridge;
    private FileChooser fileChooser;

    private long lastBackAt;
    private boolean mainFrameFailed;
    private boolean showingError;
    private String lastLoadedUrl;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Start with the splash matching the app's last internal theme (saved by ThemeController),
        // falling back to the system mode only before the page has ever reported. The manifest's
        // starting window is still the light splash; switching before super covers the activity
        // window that becomes visible immediately afterwards.
        boolean hasSavedTheme = getSharedPreferences(ThemeController.PREFS, MODE_PRIVATE)
                .contains(ThemeController.KEY_DARK);
        boolean savedDark = hasSavedTheme
                && getSharedPreferences(ThemeController.PREFS, MODE_PRIVATE)
                .getBoolean(ThemeController.KEY_DARK, false);
        boolean startDark = hasSavedTheme && savedDark;
        setTheme(startDark ? R.style.Theme_AIHot_Splash_Dark : R.style.Theme_AIHot_Splash);
        super.onCreate(savedInstanceState);
        setTheme(R.style.Theme_AIHot);
        setupWindow();
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            // Debug builds only: lets QA inspect the page with chrome://inspect / CDP.
            WebView.setWebContentsDebuggingEnabled(true);
        }
        setContentView(R.layout.activity_main);
        bindViews();

        theme = new ThemeController(this, root, refresh);
        bridge = new ShellBridge(this);
        fileChooser = new FileChooser(this);

        buildWebView();
        applyInsets();
        installBackHandler();

        String startUrl = START_URL;
        Uri deepLink = deepLinkFrom(getIntent());
        if (deepLink != null) startUrl = deepLink.toString();

        if (savedInstanceState != null && web.restoreState(savedInstanceState) != null) {
            // A restored page does not always fire onPageFinished; hook it once the DOM is back.
            web.postDelayed(new Runnable() {
                @Override
                public void run() {
                    injectPageHooks();
                }
            }, RESTORE_HOOK_DELAY_MS);
            // If the previous process died before the first navigation (or the site failed
            // early), restoreState can bring back about:blank. Do not persist a blank app.
            final String initialUrl = startUrl;
            web.postDelayed(new Runnable() {
                @Override
                public void run() {
                    String url = web == null ? null : web.getUrl();
                    if (url == null || url.isEmpty() || "about:blank".equals(url)) {
                        loadUrl(initialUrl);
                    }
                }
            }, 450L);
        } else {
            loadUrl(startUrl);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri deepLink = deepLinkFrom(intent);
        if (deepLink != null) {
            hideError();
            loadUrl(deepLink.toString());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            // The system may have changed its night mode while we were away.
            web.evaluateJavascript(Js.THEME_WATCHER, null);
        }
        // Some launchers reset the bar appearance while the app is in the background;
        // re-apply the page theme (or the system default if the page hasn't reported yet).
        if (theme != null) theme.refreshChrome();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && theme != null) theme.refreshChrome();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (fileChooser != null) fileChooser.cancel();
        if (refresh != null) refresh.setOnRefreshListener(null);
        recycleWebView();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Rotation, split-screen resize, fold/unfold, system night mode: no reload, just re-apply.
        if (!theme.hasPageTheme()) theme.applySystemDefault();
        else theme.refreshChrome();
        if (web != null) web.evaluateJavascript(Js.THEME_WATCHER, null);
        if (Build.VERSION.SDK_INT >= 30) root.requestApplyInsets();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (fileChooser != null && fileChooser.onActivityResult(requestCode, resultCode, data)) return;
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    // ------------------------------------------------------------------ wiring

    private void setupWindow() {
        Window window = getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.edgeToEdge(window);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
    }

    private void bindViews() {
        root = findViewById(R.id.root);
        refresh = findViewById(R.id.refresh);
        errorPanel = findViewById(R.id.error_panel);
        errorTitle = findViewById(R.id.error_title);
        errorMessage = findViewById(R.id.error_message);
        findViewById(R.id.error_retry).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideError();
                loadUrl(lastLoadedUrl != null ? lastLoadedUrl : START_URL);
            }
        });
        findViewById(R.id.error_browser).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openExternal(Uri.parse(lastLoadedUrl != null ? lastLoadedUrl : START_URL));
            }
        });
    }

    private void buildWebView() {
        WebView view = new WebView(this);
        view.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        view.setBackgroundColor(theme != null ? theme.currentBg() : ThemeController.LIGHT_BG);
        view.setOverScrollMode(View.OVER_SCROLL_NEVER);
        view.setVerticalScrollBarEnabled(false);
        view.setHorizontalScrollBarEnabled(false);

        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        // Keep the site's own responsive layout: layout width == the WebView's width in CSS px.
        settings.setUseWideViewPort(false);
        settings.setLoadWithOverviewMode(false);
        // Pinch-to-zoom only; no on-screen zoom buttons.
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        // Keep the site's typography; the reader can zoom the page instead of the whole UI.
        settings.setTextZoom(100);
        // target=_blank links are routed by onCreateWindow below.
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setSafeBrowsingEnabled(true);
        settings.setOffscreenPreRaster(true);
        String userAgent = settings.getUserAgentString();
        if (userAgent != null && !userAgent.contains("AIHotApp")) {
            settings.setUserAgentString(userAgent + UA_SUFFIX);
        }

        view.addJavascriptInterface(bridge, ShellBridge.NAME);
        view.setWebViewClient(new ShellClient());
        view.setWebChromeClient(new ShellChrome());
        view.setDownloadListener(new DownloadHandler());
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);

        web = view;
        refresh.addView(view);
        refresh.setOnRefreshListener(new PullToRefreshLayout.OnRefreshListener() {
            @Override
            public void onRefresh() {
                if (showingError) {
                    hideError();
                    loadUrl(lastLoadedUrl != null ? lastLoadedUrl : START_URL);
                } else if (web != null) {
                    web.reload();
                }
            }
        });
        refresh.setColors(theme.currentAccent(), theme.currentBg());
    }

    private void applyInsets() {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.applyWindowInsets(root);
        }
    }

    private void installBackHandler() {
        if (Build.VERSION.SDK_INT >= 33) {
            Api33.install(this);
        }
    }

    private void loadUrl(String url) {
        lastLoadedUrl = url;
        if (web != null) web.loadUrl(url);
    }

    // ------------------------------------------------------------------ back

    private void handleBack() {
        if (showingError) {
            hideError();
            loadUrl(lastLoadedUrl != null ? lastLoadedUrl : START_URL);
            return;
        }
        if (web == null) {
            finish();
            return;
        }
        final WebView view = web;
        // Overlays first: the site's sheets, search and menus must close before anything moves.
        view.evaluateJavascript(Js.OVERLAY_SCRIPT, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if ("overlay".equals(strip(value))) {
                    lastBackAt = 0;
                    return;
                }
                // Tabs are top-level destinations: back leaves the app (double press) instead of
                // replaying the history of tab switches.
                if (isCleanTabRoot(view.getUrl())) {
                    confirmExit();
                    return;
                }
                // Subpages: one step back in the site's own history. Tab switches no longer push
                // entries (NAV_HOOK replaces them), so this lands on the tab the reader came from.
                view.evaluateJavascript(Js.HISTORY_BACK_SCRIPT, new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String backValue) {
                        if ("back".equals(strip(backValue))) {
                            lastBackAt = 0;
                            return;
                        }
                        // No history (cold start straight into an article): go to 精选.
                        lastBackAt = 0;
                        loadUrl(START_URL);
                    }
                });
            }
        });
    }

    private static String strip(String value) {
        return value == null ? "" : value.replace("\"", "").trim();
    }

    private static final String[] TAB_ROOTS = {"/", "/hot", "/daily", "/leaderboard", "/more"};

    /** A clean tab root: one of the five tabs, without filters or a hash. */
    private static boolean isCleanTabRoot(String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        String path = uri.getPath();
        if (path == null || path.isEmpty()) path = "/";
        if (!TextUtils.isEmpty(uri.getQuery()) || !TextUtils.isEmpty(uri.getFragment())) return false;
        for (String root : TAB_ROOTS) {
            if (root.equals(path)) return true;
        }
        return false;
    }

    private void confirmExit() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastBackAt <= EXIT_WINDOW_MS) {
            finish();
        } else {
            lastBackAt = now;
            Toast.makeText(this, R.string.exit_hint, Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ navigation policy

    private boolean handleUri(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            if (isInternal(uri)) return false;
            openExternal(uri);
            return true;
        }
        if ("about".equals(scheme) || "data".equals(scheme) || "javascript".equals(scheme)) {
            return false;
        }
        if ("file".equals(scheme) || "content".equals(scheme)) {
            return true;
        }
        openExternal(uri);
        return true;
    }

    private static boolean isInternal(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) return false;
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        return host.equals(INTERNAL_HOST) || host.endsWith("." + INTERNAL_HOST);
    }

    private void openExternal(Uri uri) {
        try {
            Intent intent;
            if ("intent".equalsIgnoreCase(uri.getScheme())) {
                intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, uri);
            }
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException | URISyntaxException e) {
            Toast.makeText(this, R.string.external_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private static Uri deepLinkFrom(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return null;
        Uri data = intent.getData();
        return isInternal(data) ? data : null;
    }

    // ------------------------------------------------------------------ page callbacks (from the bridge)

    /** Called on a WebView thread by the injected watcher. */
    void onPageTheme(final String json) {
        root.post(new Runnable() {
            @Override
            public void run() {
                theme.setFromPage(json);
                if (web != null) web.setBackgroundColor(theme.currentBg());
                if (refresh != null) refresh.setPullEnabled(!theme.isModalOpen());
            }
        });
    }

    /** Called on a WebView thread by the Web Share shim. */
    void onPageShare(final String title, final String url, final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                shareText(title, url, text);
            }
        });
    }

    private void shareText(String title, String url, String text) {
        String body = text == null ? "" : text.trim();
        String link = url == null ? "" : url.trim();
        if (body.isEmpty()) {
            body = link.isEmpty() ? (lastLoadedUrl != null ? lastLoadedUrl : START_URL) : link;
        } else if (!link.isEmpty() && !body.contains(link)) {
            body = body + "\n" + link;
        }
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            if (title != null && !title.isEmpty()) send.putExtra(Intent.EXTRA_SUBJECT, title);
            send.putExtra(Intent.EXTRA_TEXT, body);
            startActivity(Intent.createChooser(send, null));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.external_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    /** Called on a WebView thread whenever the site's router navigates. */
    void onPageNavigated() {
        root.post(new Runnable() {
            @Override
            public void run() {
                lastBackAt = 0;
            }
        });
    }

    // ------------------------------------------------------------------ refresh / error / hooks

    private void injectPageHooks() {
        if (web == null) return;
        web.evaluateJavascript(Js.THEME_WATCHER, null);
        web.evaluateJavascript(Js.NAV_HOOK, null);
        web.evaluateJavascript(Js.SHARE_SHIM, null);
        web.evaluateJavascript(Js.TAB_BAR_INJECT, null);
    }

    private void showError(WebResourceError error) {
        String message;
        if (isOffline()) {
            message = getString(R.string.error_message_offline);
        } else if (error != null) {
            switch (error.getErrorCode()) {
                case WebViewClient.ERROR_HOST_LOOKUP:
                case WebViewClient.ERROR_CONNECT:
                case WebViewClient.ERROR_TIMEOUT:
                case WebViewClient.ERROR_IO:
                    message = getString(R.string.error_message_network);
                    break;
                case WebViewClient.ERROR_FAILED_SSL_HANDSHAKE:
                    message = getString(R.string.error_message_security);
                    break;
                default:
                    message = getString(R.string.error_message_generic);
                    break;
            }
        } else {
            message = getString(R.string.error_message_generic);
        }
        showErrorPanel(getString(R.string.error_title), message);
    }

    private void showErrorPanel(String title, String message) {
        showingError = true;
        errorTitle.setText(title);
        errorMessage.setText(message);
        errorPanel.setBackgroundColor(theme.currentBg());
        errorPanel.setVisibility(View.VISIBLE);
        if (web != null) web.setVisibility(View.INVISIBLE);
        refresh.setRefreshing(false);
        refresh.setPullEnabled(false);
    }

    private void hideError() {
        if (!showingError) return;
        showingError = false;
        errorPanel.setVisibility(View.GONE);
        if (web != null) web.setVisibility(View.VISIBLE);
        refresh.setPullEnabled(true);
    }

    private boolean isOffline() {
        try {
            ConnectivityManager manager =
                    (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network network = manager.getActiveNetwork();
            if (network == null) return true;
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return capabilities == null
                    || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return false;
        }
    }

    private void recycleWebView() {
        WebView old = web;
        web = null;
        if (old == null) return;
        if (old.getParent() instanceof ViewGroup) {
            ((ViewGroup) old.getParent()).removeView(old);
        }
        old.stopLoading();
        old.setWebChromeClient(null);
        old.setWebViewClient(null);
        old.setDownloadListener(null);
        old.destroy();
    }

    // ------------------------------------------------------------------ WebView clients

    private final class ShellClient extends WebViewClient {

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleUri(request.getUrl());
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            lastBackAt = 0;
            mainFrameFailed = false;
            if (url != null) lastLoadedUrl = url;
        }

        @Override
        public void onPageCommitVisible(WebView view, String url) {
            injectPageHooks();
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            refresh.setRefreshing(false);
            if (!mainFrameFailed) hideError();
            injectPageHooks();
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request,
                                    WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                mainFrameFailed = true;
                showError(error);
            }
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
            mainFrameFailed = true;
            showErrorPanel(getString(R.string.error_title),
                    getString(R.string.error_message_security));
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // The renderer died (usually out of memory). Rebuild instead of taking the app down.
            recycleWebView();
            buildWebView();
            loadUrl(lastLoadedUrl != null ? lastLoadedUrl : START_URL);
            return true;
        }
    }

    private final class ShellChrome extends WebChromeClient {

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                      Message resultMsg) {
            // target="_blank"/window.open: capture the URL, then route it (in-app for aihot.news,
            // system browser for everything else).
            final WebView probe = new WebView(MainActivity.this);
            probe.getSettings().setJavaScriptEnabled(true);
            probe.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if (uri != null) {
                        if (isInternal(uri)) {
                            hideError();
                            loadUrl(uri.toString());
                        } else {
                            openExternal(uri);
                        }
                    }
                    probe.destroy();
                    return true;
                }
            });
            if (resultMsg != null && resultMsg.obj instanceof WebView.WebViewTransport) {
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(probe);
                resultMsg.sendToTarget();
                return true;
            }
            probe.destroy();
            return false;
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            fileChooser.open(params, callback);
            return true;
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            // The site does not need camera/microphone; deny rather than prompt.
            if (request != null) request.deny();
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin,
                                                       GeolocationPermissions.Callback callback) {
            if (callback != null) callback.invoke(origin, false, false);
        }
    }

    private final class DownloadHandler implements DownloadListener {
        @Override
        public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                    String mimeType, long contentLength) {
            WebDownloader.start(MainActivity.this, url, userAgent, contentDisposition,
                    mimeType, contentLength);
        }
    }

    // ------------------------------------------------------------------ API-level islands

    /** API 30+: edge-to-edge and insets. Kept in its own class so older releases never load it. */
    private static final class Api30 {
        static void edgeToEdge(Window window) {
            window.setDecorFitsSystemWindows(false);
        }

        static void applyWindowInsets(final View root) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
                    android.graphics.Insets bars = insets.getInsets(
                            android.view.WindowInsets.Type.systemBars()
                                    | android.view.WindowInsets.Type.displayCutout());
                    android.graphics.Insets ime = insets.getInsets(
                            android.view.WindowInsets.Type.ime());
                    int bottom = Math.max(bars.bottom, ime.bottom);
                    v.setPadding(bars.left, bars.top, bars.right, bottom);
                    return insets;
                }
            });
            root.requestApplyInsets();
        }
    }

    /** API 33+: predictive back. */
    private static final class Api33 {
        static void install(final MainActivity activity) {
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            activity.handleBack();
                        }
                    });
        }
    }
}
