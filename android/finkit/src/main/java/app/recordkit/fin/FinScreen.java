package app.recordkit.fin;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

// 재정 기록 화면 원본 한 벌(2026-11-15 룡 「기록 앱은 동일, 라이프 RPG는 비추는 창」·「하나로 모으자」).
// 재정 기록 앱 MainActivity와 라이프 RPG 👛 지갑 장부(WalletActivity)가 이 클래스를 이어받는다.
// 화면 = 재정 기록 사이트를 그대로 띄운다(사이트를 고치면 두 앱이 바로 바뀐다). 앱으로 돌아오면 새로 불러오고, 뒤로 가기는 사이트의 appBack 먼저.
// 새 버전 확인(재정 기록 앱)·자동 로그인(라이프 RPG)처럼 앱마다 다른 것은 이어받는 쪽에서.
public abstract class FinScreen extends Activity {
    public static final String BASE = "https://ggorotls-prog.github.io/faith-budget/";

    protected WebView web;

    // 인터넷이 없어 사이트를 못 열면 영어 오류 화면 대신 우리말 안내와 「다시 열기」(2026-12-23). 두 창이 같이 쓴다
    static void showOffline(WebView v, String url) {
        v.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:17px sans-serif;background:#f6f5f1;color:#1f1f1d;text-align:center;padding:48px 20px'>"
                + "<p>인터넷이 안 돼서 못 열었어요.<br>적은 기록은 그대로 있어요.</p><p><a href='" + url.replace("&", "&amp;").replace("'", "%27")
                + "' style='display:inline-block;background:#1f6f54;color:#fff;text-decoration:none;border-radius:10px;padding:13px 28px;font-weight:700'>다시 열기</a></p>", "text/html", "utf-8", null);
    }

    /** 사이트가 다 열렸을 때(라이프 RPG는 여기서 자동 로그인) */
    protected void onPageReady() {}

    // 맨 위 시계 줄은 화면 머리와 같은 색(2026-12-31, 안드로이드 15는 시계 줄 색을 정해도 안 칠해져 그 자리에 색 띠를 깐다).
    // 색은 사이트가 적어 둔 theme-color를 따른다: 사이트에서 머리 색을 바꾸면 여기도 바뀐다. 없는 화면(인터넷 안내)은 바탕색
    private View strip;

    private void paintTop(int color) {
        boolean dark = Color.luminance(color) < 0.5f;
        strip.setBackgroundColor(color);
        getWindow().setStatusBarColor(color);
        if (Build.VERSION.SDK_INT >= 30) {
            int black = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS; // 시계 글자를 검게
            getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : black, black);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    private void matchTop(WebView view) {
        view.evaluateJavascript("(function(){var m=[].find.call(document.querySelectorAll('meta[name=theme-color]'),function(e){return !e.media||matchMedia(e.media).matches});return m?m.content:''})()", r -> {
            int color = Color.parseColor("#f6f5f1");
            try { color = Color.parseColor(r.replace("\"", "")); } catch (Exception ignored) {}
            if (view == web) paintTop(color);
        });
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#f6f5f1"));
        web = new WebView(this);
        // 폰의 자동 완성(삼성 패스 등)을 끈다. 다른 앱에서 로그인 칸의 키보드가 안 뜬 적이 있다(2026-10-30)
        web.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        root.addView(web);
        // 시계 줄 띠 아래에 화면을 둔다
        strip = new View(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.parseColor("#f6f5f1"));
        page.addView(strip, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));
        page.addView(root, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(page);
        paintTop(Color.parseColor("#0e4a3a")); // 화면이 뜨기 전 색

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().getInsetsController().setSystemBarsAppearance(
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            page.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
                strip.getLayoutParams().height = bars.top;
                strip.requestLayout();
                return WindowInsets.CONSUMED;
            });
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        // 사이트 메뉴 「🔔 은행·카드 알림 켜기」가 부른다(2026-11-16 룡: 앱에서 내가 쓰는 앱 알림을 켤 수 있게)
        web.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void noticeSetup() { runOnUiThread(() -> FinNoticeSetup.show(FinScreen.this)); }
        }, "AndroidFin");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (Uri.parse(BASE).getHost().equals(req.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl())); } catch (Exception ignored) {}
                return true;
            }

            private boolean bad;   // 못 연 화면에는 로그인 넣기(onPageReady)를 하지 않는다

            @Override
            public void onPageCommitVisible(WebView view, String url) { matchTop(view); }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) { bad = false; }

            @Override
            public void onPageFinished(WebView view, String url) { if (!bad && url != null && url.startsWith(BASE)) onPageReady(); }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, android.webkit.WebResourceError err) {
                if (!req.isForMainFrame()) return;
                bad = true;
                showOffline(view, BASE);
            }

            // 폰이 메모리가 모자라 화면을 끊어도 앱이 같이 꺼지지 않게 다시 연다
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                root.removeView(view);
                view.destroy();
                web = null;
                recreate();
                return true;
            }
        });

        web.loadUrl(BASE);
        // 가상 폰 시험·바로 가기: 이 표시를 붙여 열면 「은행·카드 알림 켜기」 창부터 뜬다
        if (getIntent().getBooleanExtra("notice_setup", false)) root.post(() -> FinNoticeSetup.show(this));
    }

    // 앱으로 돌아오면 사이트를 새로 불러온다(다른 데서 적은 것이 바로 보이게)
    @Override
    protected void onResume() {
        super.onResume();
        FinNotice.check(getApplicationContext());
        if (web != null) web.evaluateJavascript("window.refresh&&window.refresh()", null);
    }

    // 두었던 창을 다시 부른 때: 위에서 쓰는 표시(notice_setup)가 있으면 그 창을 띄운다
    @Override
    protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (web != null && i != null && i.getBooleanExtra("notice_setup", false)) web.post(() -> FinNoticeSetup.show(this));
    }

    /** 뒤로 가기로 나갈 때 닫지 않고 둘까. 지금은 마이 라이프가 룡 폰에서만 켠다(2026-12-31, 써 보고 모두에게) */
    protected boolean keepOpen() { return false; }

    // 뒤로 가기: 사이트의 appBack(열린 창 → 직전 화면)을 먼저. 더 갈 데가 없으면 이 창을 뒤로.
    // 닫지 않고 뒤로 보내 둔다: 다시 누르면 새로 열지 않고 바로 보인다(2026-12-31 룡 「클릭하는 속도 0.1초로」). 못 연 화면·로그인 화면이면 전처럼 닫는다
    // (2026-11-11 룡 「만든 앱들 뒤로 가기 하면 꺼지는 게 아니라 전 단계로」)
    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("(function(){try{if(!window.appBack)return 'x';if(appBack())return 'back';return document.querySelector('#auth:not([hidden])')?'x':'keep'}catch(e){return 'x'}})()", r -> {
            if ("\"back\"".equals(r)) return;
            if ("\"keep\"".equals(r) && keepOpen() && isTaskRoot() && moveTaskToBack(true)) return;
            FinScreen.super.onBackPressed();
        });
    }
}
