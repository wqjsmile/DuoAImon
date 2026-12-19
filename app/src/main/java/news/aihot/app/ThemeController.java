package news.aihot.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.json.JSONObject;

/**
 * Keeps the native chrome on the web page's appearance.
 *
 * <p>The site paints itself from CSS variables on {@code <html data-theme="light|dark">}
 * ({@code --bg}, {@code --accent}); a MutationObserver in the page reports the resolved values
 * through {@link ShellBridge}. This class mirrors them onto the window background, the
 * status/navigation bar icon colouring and the pull-to-refresh indicator, so there is no white
 * band under a dark page and no dark band under a light one.
 */
final class ThemeController {

    static final int LIGHT_BG = 0xFFFAF9F6;
    static final int DARK_BG = 0xFF13191C;
    static final int LIGHT_ACCENT = 0xFF176B75;
    static final int DARK_ACCENT = 0xFF12CCD8;

    static final String PREFS = "aihot_theme";
    static final String KEY_DARK = "page_dark";
    static final String KEY_BG = "page_bg";
    static final String KEY_ACCENT = "page_accent";

    private final Activity activity;
    private final View root;
    private final PullToRefreshLayout refresh;

    private int background;
    private int accent;
    private boolean dark;
    private boolean modal;
    private boolean pageTheme;

    ThemeController(Activity activity, View root, PullToRefreshLayout refresh) {
        this.activity = activity;
        this.root = root;
        this.refresh = refresh;
        // The page's last reported theme is more authoritative than the system night mode:
        // the user may have chosen light/dark inside the site. Use it for the first frame,
        // the splash window and the system bars so they match the app's own setting.
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.contains(KEY_DARK) && prefs.contains(KEY_BG)) {
            pageTheme = true;
            boolean savedDark = prefs.getBoolean(KEY_DARK, false);
            set(prefs.getInt(KEY_BG, savedDark ? DARK_BG : LIGHT_BG),
                    prefs.getInt(KEY_ACCENT, savedDark ? DARK_ACCENT : LIGHT_ACCENT),
                    savedDark);
        } else {
            applySystemDefault();
        }
    }

    /**
     * First frame, before the page has reported a theme. The shell is a light-first app and
     * the WebView page reports its own theme within a moment; painting a dark window here
     * would flash a dark band under a light page whenever the system is in dark mode.
     */
    void applySystemDefault() {
        set(LIGHT_BG, LIGHT_ACCENT, false);
    }

    /** Applies the page's reported appearance. Invalid or missing values keep the current ones. */
    void setFromPage(String json) {
        if (json == null || json.isEmpty()) return;
        try {
            JSONObject payload = new JSONObject(json);
            boolean nextDark = payload.optBoolean("dark", dark);
            int fallbackBg = nextDark ? DARK_BG : LIGHT_BG;
            int fallbackAccent = nextDark ? DARK_ACCENT : LIGHT_ACCENT;
            int nextBg = parseCssColor(payload.optString("bg", ""), fallbackBg);
            int nextAccent = parseCssColor(payload.optString("accent", ""), fallbackAccent);
            modal = payload.optBoolean("modal", false);
            pageTheme = true;
            set(nextBg, nextAccent, nextDark);
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_DARK, nextDark)
                    .putInt(KEY_BG, nextBg)
                    .putInt(KEY_ACCENT, nextAccent)
                    .apply();
        } catch (Exception ignored) {
            // A malformed payload must never take the app down; keep the previous colours.
        }
    }

    private void set(int bg, int accentColor, boolean night) {
        this.background = bg;
        this.accent = accentColor;
        this.dark = night;
        apply();
    }

    private void apply() {
        if (root != null) root.setBackgroundColor(background);
        if (refresh != null) refresh.setColors(accent, background);

        Window window = activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(background));

        // Paint the bars from the PAGE theme, not the system night mode. API 30+ usually runs
        // edge-to-edge (the bar area is the root/decor background), but MIUI/HyperOS can keep
        // the bars opaque and resolve them from the window/theme. Setting both the legacy
        // colours and the edge-to-edge background keeps the bars aligned with the page on both
        // kinds of launchers, including when system dark != app light.
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.setStatusBarColor(background);
        window.setNavigationBarColor(background);
        if (Build.VERSION.SDK_INT >= 28) window.setNavigationBarDividerColor(background);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        window.getDecorView().setBackgroundColor(background);

        int flags = window.getDecorView().getSystemUiVisibility();
        flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);

        if (Build.VERSION.SDK_INT >= 30) {
            chromeApi30(window);
        }
    }

    private void chromeApi30(Window window) {
        // Edge-to-edge: the root view is padded by the insets and paints the bar area with `background`.
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(dark ? 0 : lightBars, lightBars);
        }
    }

    /** True once the page has reported its own tokens (so system changes should not override them). */
    boolean hasPageTheme() {
        return pageTheme;
    }

    /** Re-applies the current colours after a configuration change. */
    void refreshChrome() {
        apply();
    }

    int currentBg() {
        return background;
    }

    int currentAccent() {
        return accent;
    }

    boolean isDark() {
        return dark;
    }

    /** True while the page shows a dialog or bottom sheet (it locks scrolling then). */
    boolean isModalOpen() {
        return modal;
    }

    /** Parses the CSS colours the site reports: #rgb, #rrggbb, #rrggbbaa, rgb()/rgba(). */
    static int parseCssColor(String value, int fallback) {
        if (value == null) return fallback;
        String raw = value.trim();
        if (raw.isEmpty()) return fallback;

        try {
            if (raw.charAt(0) == '#') {
                if (raw.length() == 4) {
                    StringBuilder expanded = new StringBuilder("#");
                    for (int i = 1; i < 4; i++) {
                        char c = raw.charAt(i);
                        expanded.append(c).append(c);
                    }
                    return Color.parseColor(expanded.toString());
                }
                if (raw.length() == 7 || raw.length() == 9) {
                    return Color.parseColor(raw);
                }
                return fallback;
            }
            if (raw.startsWith("rgb")) {
                int open = raw.indexOf('(');
                int close = raw.indexOf(')');
                if (open < 0 || close < open) return fallback;
                String[] parts = raw.substring(open + 1, close).split(",");
                if (parts.length < 3) return fallback;
                int r = clampChannel(Float.parseFloat(parts[0].trim()));
                int g = clampChannel(Float.parseFloat(parts[1].trim()));
                int b = clampChannel(Float.parseFloat(parts[2].trim()));
                int alpha = 255;
                if (parts.length >= 4) {
                    String a = parts[3].trim();
                    alpha = a.endsWith("%")
                            ? clampChannel(Float.parseFloat(a.substring(0, a.length() - 1)) * 2.55f)
                            : clampChannel(Float.parseFloat(a) * 255f);
                }
                return Color.argb(alpha, r, g, b);
            }
        } catch (Exception ignored) {
            // Fall through to the caller's default.
        }
        return fallback;
    }

    private static int clampChannel(float channel) {
        int rounded = Math.round(channel);
        return rounded < 0 ? 0 : (rounded > 255 ? 255 : rounded);
    }
}
