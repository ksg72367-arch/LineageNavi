package life.linclan.navi;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * 린클랜 네비 (안드로이드)
 *  · ui : 앱 화면 (assets/app.html)
 *  · nc : 리니지 클래식 홈페이지 (로그인 · 데이터 받기). 평소엔 숨겨 두고 로그인할 때만 보여 줌.
 * nc 페이지에 assets/nc.js 를 심어 홈페이지와 같은 쿠키로 경험치 · 인벤토리를 받아 ui 로 넘긴다.
 */
public class MainActivity extends Activity {
    static final String NC_HOME = "https://lineageclassic.plaync.com/ko-kr/board/notice/list";
    static final String NC_LOGIN = "https://login.plaync.com/nclogin/signin?site_id=13&return_url="
            + "https%3A%2F%2Flineageclassic.plaync.com%2Fko-kr%2Fboard%2Fnotice%2Flist";
    static final long EXP_EVERY = 10_000, INV_EVERY = 30_000;

    WebView ui, nc;
    LinearLayout ncPanel;
    TextView ncTitle;
    final Handler h = new Handler(Looper.getMainLooper());
    SharedPreferences sp;
    String ncJs = "";
    boolean resumed = false, ncShown = false, wantLogin = false;
    long lastInv = 0;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("navi", MODE_PRIVATE);
        getWindow().setStatusBarColor(Color.parseColor("#8d341f"));
        ncJs = asset("nc.js");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#171717"));

        ui = new WebView(this);
        setup(ui);
        ui.addJavascriptInterface(new UiBridge(), "Navi");
        ui.setWebViewClient(new WebViewClient());
        ui.loadDataWithBaseURL("https://navi.linclan.life/", asset("app.html"), "text/html", "utf-8", null);
        root.addView(ui, new FrameLayout.LayoutParams(-1, -1));

        // 엔씨 홈페이지 패널 (상단 바 + 웹뷰)
        ncPanel = new LinearLayout(this);
        ncPanel.setOrientation(LinearLayout.VERTICAL);
        ncPanel.setBackgroundColor(Color.parseColor("#171717"));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Color.parseColor("#8d341f"));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(8);
        bar.setPadding(p, p, p, p);
        ncTitle = new TextView(this);
        ncTitle.setText("엔씨 로그인");
        ncTitle.setTextColor(Color.WHITE);
        ncTitle.setTextSize(15);
        bar.addView(ncTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = new Button(this);
        close.setText("네비로 돌아가기");
        close.setAllCaps(false);
        close.setOnClickListener(v -> showNc(false));
        bar.addView(close);
        ncPanel.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        nc = new WebView(this);
        setup(nc);
        WebSettings s = nc.getSettings();
        s.setUserAgentString(s.getUserAgentString().replace("; wv", "").replace("Version/4.0 ", ""));
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(nc, true);
        nc.addJavascriptInterface(new NcBridge(), "NCB");
        nc.setWebChromeClient(new WebChromeClient());
        nc.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                return !("http".equals(sc) || "https".equals(sc));     // 앱 호출 링크 등은 무시
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                boolean onLc = url != null && url.contains("lineageclassic.plaync.com");
                if (onLc) v.evaluateJavascript(ncJs, null);
                if (onLc && ncShown && wantLogin) {           // 로그인 끝 → 네비로 돌아감 (nc.js 가 로그인 확인 후 'ready' 를 보냄)
                    v.evaluateJavascript("window.__lcApp&&__lcApp.check()", null);
                }
                toUi("{\"type\":\"page\",\"lc\":" + onLc + "}");
            }
        });
        ncPanel.addView(nc, new LinearLayout.LayoutParams(-1, 0, 1));
        ncPanel.setVisibility(View.GONE);
        root.addView(ncPanel, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
        nc.loadUrl(NC_HOME);
        if (sp.getBoolean("keepOn", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void setup(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        w.setBackgroundColor(Color.parseColor("#171717"));
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    String asset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } catch (Exception e) { return ""; }
    }

    void showNc(boolean on) {
        ncShown = on;
        if (!on) wantLogin = false;
        ncPanel.setVisibility(on ? View.VISIBLE : View.GONE);
        toUi("{\"type\":\"panel\",\"on\":" + on + "}");
    }

    void toUi(String json) {
        h.post(() -> ui.evaluateJavascript("window.onNC&&onNC(" + JSONObject.quote(json) + ")", null));
    }

    String want() { return sp.getString("char", ""); }

    final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            String w = JSONObject.quote(want());
            nc.evaluateJavascript("window.__lcApp&&__lcApp.exp(" + w + ")", null);
            long now = System.currentTimeMillis();
            if (now - lastInv >= INV_EVERY) {
                lastInv = now;
                nc.evaluateJavascript("window.__lcApp&&__lcApp.inv(" + w + ")", null);
            }
            h.postDelayed(this, EXP_EVERY);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        nc.onResume();
        h.removeCallbacks(poll);
        h.postDelayed(poll, 1500);
    }

    @Override
    protected void onPause() {
        resumed = false;
        h.removeCallbacks(poll);
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (ncShown) {
            if (nc.canGoBack() && !String.valueOf(nc.getUrl()).contains("lineageclassic.plaync.com")) nc.goBack();
            else showNc(false);
            return;
        }
        super.onBackPressed();
    }

    /** nc.js → 앱 */
    class NcBridge {
        @JavascriptInterface
        public void post(String json) {
            h.post(() -> {
                try {
                    JSONObject o = new JSONObject(json);
                    String t = o.optString("type");
                    if ("login".equals(t)) {                       // 로그인 풀림
                        if (wantLogin || ncShown) { if (!String.valueOf(nc.getUrl()).contains("login.plaync.com")) nc.loadUrl(NC_LOGIN); }
                    } else if ("ready".equals(t)) {                // 로그인 확인됨
                        if (wantLogin) showNc(false);
                    }
                } catch (Exception ignored) { }
                toUi(json);
            });
        }
    }

    /** 앱 화면(app.html) → 앱 */
    class UiBridge {
        @JavascriptInterface
        public void login() {
            h.post(() -> { wantLogin = true; ncTitle.setText("엔씨 로그인 — 로그인하면 자동으로 돌아갑니다"); showNc(true); nc.loadUrl(NC_LOGIN); });
        }

        @JavascriptInterface
        public void otherAccount() {
            h.post(() -> {
                CookieManager.getInstance().removeAllCookies(ok -> {
                    CookieManager.getInstance().flush();
                    wantLogin = true; ncTitle.setText("다른 계정으로 로그인"); showNc(true); nc.loadUrl(NC_LOGIN);
                });
            });
        }

        @JavascriptInterface
        public void showHome() {
            h.post(() -> { wantLogin = false; ncTitle.setText("리니지 클래식 홈페이지"); showNc(true); });
        }

        @JavascriptInterface
        public void setChar(String name) {
            sp.edit().putString("char", name == null ? "" : name.trim()).apply();
            h.post(() -> { lastInv = 0; h.removeCallbacks(poll); if (resumed) h.postDelayed(poll, 300); });
        }

        @JavascriptInterface
        public String getChar() { return want(); }

        @JavascriptInterface
        public void refresh() {
            h.post(() -> { lastInv = 0; h.removeCallbacks(poll); if (resumed) h.post(poll); });
        }

        @JavascriptInterface
        public void keepOn(boolean on) {
            sp.edit().putBoolean("keepOn", on).apply();
            h.post(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        @JavascriptInterface
        public boolean isKeepOn() { return sp.getBoolean("keepOn", false); }

        @JavascriptInterface
        public String version() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
        }
    }
}
