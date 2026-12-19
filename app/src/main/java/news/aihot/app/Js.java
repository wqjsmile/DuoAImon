package news.aihot.app;

/**
 * Scripts injected into every page of the site.
 *
 * <p>They are intentionally small and defensive: any exception is swallowed inside the page, all
 * hooks are idempotent, and no site internals are patched. The site keeps owning its DOM, routing
 * and rendering; the app only listens and adjusts the presentation.
 */
final class Js {

    private Js() {
    }

    /**
     * Reports the page's appearance and dialog state to {@link ShellBridge#theme(String)} and keeps
     * reporting when the reader switches theme in "我的" (the site flips {@code data-theme} in place,
     * without a reload) or when the system night mode changes while the site follows it.
     */
    static final String THEME_WATCHER =
            "(function(){"
            + "try{"
            + "if(window.__aihotShellReady){if(window.__aihotReport){window.__aihotReport();}return;}"
            + "window.__aihotShellReady=1;"
            + "window.__aihotReport=function(){"
            + "try{"
            + "var de=document.documentElement;"
            + "var cs=window.getComputedStyle(de);"
            + "var meta=document.querySelector('meta[name=\"theme-color\"]');"
            + "var payload={"
            + "dark:de.getAttribute('data-theme')==='dark',"
            + "bg:(cs.getPropertyValue('--bg')||'').trim()||((meta&&meta.content)||''),"
            + "surface:(cs.getPropertyValue('--surface')||'').trim(),"
            + "accent:(cs.getPropertyValue('--accent')||'').trim(),"
            + "modal:de.style.overflow==='hidden',"
            + "path:location.pathname"
            + "};"
            + "if(window.AihotShell&&window.AihotShell.theme){window.AihotShell.theme(JSON.stringify(payload));}"
            + "}catch(e){}"
            + "};"
            + "var mo=new MutationObserver(function(){window.__aihotReport();});"
            + "mo.observe(document.documentElement,{attributes:true,attributeFilter:['data-theme','data-font','style']});"
            + "try{var mq=window.matchMedia('(prefers-color-scheme: dark)');"
            + "if(mq.addEventListener){mq.addEventListener('change',window.__aihotReport);}"
            + "else if(mq.addListener){mq.addListener(window.__aihotReport);}}catch(e){}"
            + "window.__aihotReport();"
            + "}catch(e){}"
            + "})();";

    /**
     * Tracks client-side route changes and resets the double-back window. Navigation is left exactly as
     * the site wrote it; native back exits at a tab root instead of unwinding tab history.
     */
    static final String NAV_HOOK =
            "(function(){"
            + "if(window.__aihotNavHook){return;}"
            + "window.__aihotNavHook=1;"
            + "function ping(){try{if(window.AihotShell&&window.AihotShell.nav){window.AihotShell.nav();}}catch(e){}}"
            + "try{var p=history.pushState,r=history.replaceState;"
            + "history.pushState=function(){var out=p.apply(this,arguments);ping();return out;};"
            + "history.replaceState=function(){var out=r.apply(this,arguments);ping();return out;};}catch(e){}"
            + "window.addEventListener('popstate',ping);"
            + "})();";

    /**
     * Asked on every back press BEFORE native history is touched: is a page overlay open?
     *
     * <p>The site keeps some overlays mounted while closed (the search dialog), and it has overlays
     * without {@code aria-modal} (the 热点 faces popover), so a naive selector would swallow every
     * back press. Only a visible, non-inert dialog, a visible menu, or the site's scroll lock count.
     * Returns "overlay" (Escape dispatched, consume the press) or "none".</p>
     */
    static final String OVERLAY_SCRIPT =
            "(function(){"
            + "try{"
            + "function shown(el){"
            + "if(!el){return false;}"
            + "var cs=window.getComputedStyle(el);"
            + "if(cs.display==='none'||cs.visibility==='hidden'||parseFloat(cs.opacity)===0){return false;}"
            + "var r=el.getBoundingClientRect();"
            + "return r.width>0&&r.height>0;"
            + "}"
            + "function esc(){"
            + "document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',code:'Escape',keyCode:27,which:27,bubbles:true,cancelable:true}));"
            + "}"
            + "var dlgs=document.querySelectorAll('[role=\"dialog\"][aria-modal=\"true\"]');"
            + "for(var i=dlgs.length-1;i>=0;i--){"
            + "var d=dlgs[i];"
            + "if(!d.hasAttribute('inert')&&shown(d)){esc();return 'overlay';}"
            + "}"
            + "var menus=document.querySelectorAll('[role=\"menu\"]');"
            + "for(var j=menus.length-1;j>=0;j--){"
            + "if(shown(menus[j])){esc();return 'overlay';}"
            + "}"
            + "if(document.documentElement.style.overflow==='hidden'){esc();return 'overlay';}"
            + "return 'none';"
            + "}catch(e){return 'none';}"
            + "})();";

    /**
     * Moves one entry back in the site's own history when there is one. The site keeps its position
     * in {@code history.state.idx}; {@code WebView.canGoBack()} does not count every client-side
     * pushState, so the page is the authority. Returns "back" or "none".
     */
    static final String HISTORY_BACK_SCRIPT =
            "(function(){"
            + "try{"
            + "var idx=(history.state&&typeof history.state.idx==='number')?history.state.idx:0;"
            + "if(idx>0){history.back();return 'back';}"
            + "return 'none';"
            + "}catch(e){return 'none';}"
            + "})();";

    /**
     * Android WebView has no Web Share API, so the site's "分享" action would fall back to copying.
     * This shim routes it to the Android share sheet. File sharing is left alone: the site only
     * asks for it when navigator.canShare() exists, and the poster still has "保存图片".
     */
    static final String SHARE_SHIM =
            "(function(){"
            + "if(navigator.share){return;}"
            + "navigator.share=function(data){"
            + "try{"
            + "var d=data||{};"
            + "if(window.AihotShell&&AihotShell.share){"
            + "AihotShell.share(d.title||'',d.url||'',d.text||'');"
            + "return Promise.resolve();"
            + "}"
            + "}catch(e){}"
            + "return Promise.reject(new Error('share-unsupported'));"
            + "};"
            + "})();";

    /**
     * The bottom bar becomes a floating frosted card (phone shell only, below 961px).
     *
     * <p>The site's own bar is a full-bleed 50px strip; we keep its markup and interactions, drop its
     * background, and turn its inner grid into a 60px rounded card with a blur, a hairline and a soft
     * shadow. The 60 + 12px bottom gap equals the 72px the site already reserves under the list, so
     * content is not covered. Article pages hide the tab bar and keep their own reading toolbar.</p>
     */
    static final String TAB_BAR_CSS =
            "@media (max-width:960px){"
            + "nav[aria-label='底部导航']{"
            + "background:transparent!important;"
            + "box-shadow:none!important;"
            + "backdrop-filter:none!important;"
            + "-webkit-backdrop-filter:none!important;"
            + "padding-left:calc(env(safe-area-inset-left,0px) + 16px)!important;"
            + "padding-right:calc(env(safe-area-inset-right,0px) + 16px)!important;"
            + "padding-bottom:calc(env(safe-area-inset-bottom,0px) + 12px)!important;"
            + "pointer-events:none;"
            + "}"
            + "nav[aria-label='底部导航']>div{"
            + "pointer-events:auto;"
            + "position:relative;"
            + "width:100%!important;"
            + "max-width:560px!important;"
            + "height:60px!important;"
            + "border-radius:22px;"
            + "background-color:rgba(255,255,255,.88);"
            + "background-color:color-mix(in srgb,var(--surface) 86%,transparent);"
            + "background-image:linear-gradient(180deg,rgba(255,255,255,.28),rgba(255,255,255,0) 58%);"
            + "border:1px solid color-mix(in srgb,var(--line) 72%,transparent);"
            + "box-shadow:0 14px 34px -12px rgba(10,22,26,.35),0 3px 10px -4px rgba(10,22,26,.18),inset 0 1px 0 rgba(255,255,255,.5);"
            + "backdrop-filter:blur(16px) saturate(1.6);"
            + "-webkit-backdrop-filter:blur(16px) saturate(1.6);"
            + "overflow:hidden;"
            + "}"
            + "[data-theme='dark'] nav[aria-label='底部导航']>div{"
            + "background-color:rgba(26,34,38,.86);"
            + "background-color:color-mix(in srgb,var(--surface) 84%,transparent);"
            + "background-image:linear-gradient(180deg,rgba(255,255,255,.10),rgba(255,255,255,0) 58%);"
            + "border-color:color-mix(in srgb,var(--line-strong) 80%,transparent);"
            + "box-shadow:0 16px 38px -12px rgba(0,0,0,.65),inset 0 1px 0 rgba(255,255,255,.08);"
            + "}"
            + "nav[aria-label='底部导航'] a{margin:6px 3px;border-radius:15px;"
            + "-webkit-tap-highlight-color:transparent;touch-action:manipulation;"
            + "transition:transform 150ms var(--ease-out-quart),background-color 180ms var(--ease-out-quart);}"
            + "nav[aria-label='底部导航'] a[aria-current='page']{background:var(--accent-soft);}"
            + "nav[aria-label='底部导航'] a:active,nav[aria-label='底部导航'] a.aihot-pressed{"
            + "transform:scale(.95);background:color-mix(in srgb,var(--accent) 14%,transparent);"
            + "transition-duration:0s;}"
            // Keep the 精选/全部 segmented control from sitting flush on the hot card border.
            + "main#main div.pb-6>section.card{margin-top:12px!important;}"
            + "}";

    /** Injects {@link #TAB_BAR_CSS} once per document, plus the instant press feedback. */
    static final String TAB_BAR_INJECT =
            "(function(){"
            + "try{"
            + "if(!document.getElementById('aihot-tabbar-css')){"
            + "var s=document.createElement('style');"
            + "s.id='aihot-tabbar-css';"
            + "s.textContent=`" + TAB_BAR_CSS + "`;"
            + "document.head.appendChild(s);"
            + "}"
            + "if(!window.__aihotTabPress){"
            + "window.__aihotTabPress=1;"
            + "var SEL=\"nav[aria-label='底部导航'] a\";"
            + "function find(e){try{return e.target&&e.target.closest?e.target.closest(SEL):null;}catch(x){return null;}}"
            + "function clear(e){var a=find(e);if(a){a.classList.remove('aihot-pressed');}}"
            + "document.addEventListener('pointerdown',function(e){var a=find(e);if(a){a.classList.add('aihot-pressed');}},true);"
            + "['pointerup','pointercancel','click'].forEach(function(t){document.addEventListener(t,clear,true);});"
            + "}"
            + "}catch(e){}"
            + "})();";
}
