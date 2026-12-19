package news.aihot.app;

import android.webkit.JavascriptInterface;

/**
 * The one object exposed to the page as {@code window.AihotShell}.
 *
 * <p>It is deliberately write-only from the page's point of view: the page can report its theme,
 * its dialog state and client-side navigations, and nothing else. The app only ever loads
 * {@code aihot.news}, and external sites are handed to the system browser, so this bridge is not
 * reachable from third-party content.
 */
public final class ShellBridge {

    static final String NAME = "AihotShell";

    private final MainActivity activity;

    ShellBridge(MainActivity activity) {
        this.activity = activity;
    }

    /** Called by the injected watcher: {dark, bg, surface, accent, modal}. */
    @JavascriptInterface
    public void theme(String json) {
        activity.onPageTheme(json);
    }

    /** Called by the injected Web Share shim (title, url, text). */
    @JavascriptInterface
    public void share(String title, String url, String text) {
        activity.onPageShare(title, url, text);
    }

    /** Called by the injected history hook whenever the SPA navigates. */
    @JavascriptInterface
    public void nav() {
        activity.onPageNavigated();
    }
}
