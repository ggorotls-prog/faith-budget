package app.recordkit.fin;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

// 빠른 기록 창 원본 한 벌(2026-11-03 룡: 위젯은 필수, One hand는 만들어 두고 쓰는 사람 마음. 2026-11-15 「하나로 모으자」).
// 재정 기록 앱 QuickActivity와 라이프 RPG 👛 지갑(WalletQuickActivity)이 이어받는다.
// 앱 전체를 열지 않고 투명 창에 사이트의 기록 화면(?quick=1)만 띄운다. 업무 기록 앱의 「할 일 적기」와 같은 방식이라
// One hand로 열어도 보던 화면 위에 뜨고, 저장하면 사이트가 Android.close()를 불러 창이 닫힌다.
// 위젯 − 지출 / + 수입 버튼은 EXTRA_KIND로 종류를 정해 연다.
public abstract class FinQuick extends Activity {
    public static final String EXTRA_KIND = "kind";
    /** 「기록할까요?」 알림에서 열렸을 때 그 건의 번호(FinPending id) */
    public static final String EXTRA_PENDING = "pending";

    protected WebView web;

    /** 사이트가 다 열렸을 때(라이프 RPG는 여기서 자동 로그인) */
    protected void onPageReady() {}

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);   // 사이트가 둥근 카드를 그리고 바깥은 비친다
        web.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        root.addView(web);
        setContentView(root);

        // 화면 가운데 둥근 카드(2026-11-03 룡: 위젯 밑이 아니라 가운데). 높이는 화면의 7/10, 키패드까지 보이는 크기
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.round(dm.widthPixels * 0.94f), h = Math.round(dm.heightPixels * 0.70f);
        getWindow().setLayout(w, h);
        getWindow().setGravity(Gravity.CENTER);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);   // 로그인·장부 기억은 본 앱과 같은 저장소를 쓴다
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (Uri.parse(FinScreen.BASE).getHost().equals(req.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl())); } catch (Exception ignored) {}
                return true;
            }

            private boolean bad;   // 못 연 화면에는 로그인 넣기(onPageReady)를 하지 않는다

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) { bad = false; }

            @Override
            public void onPageFinished(WebView view, String url) { if (!bad && url != null && url.startsWith(FinScreen.BASE)) onPageReady(); }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, android.webkit.WebResourceError err) {
                if (!req.isForMainFrame()) return;
                bad = true;
                FinScreen.showOffline(view, req.getUrl().toString());
            }

            // 폰이 메모리가 모자라 화면을 끊으면 앱까지 꺼지지 않게 이 창만 닫는다
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                root.removeView(view);
                view.destroy();
                web = null;
                finish();
                return true;
            }
        });

        String kind = getIntent().getStringExtra(EXTRA_KIND);
        // 주소 끝 t = 화면은 늘 새로 받는다(지출 창만 옛 화면이 남던 일, 2026-11-03). 글꼴은 폰에 둔 것을 쓴다(열 때마다 글꼴 10개를 다시 받던 일, 2026-12-26)
        String url = FinScreen.BASE + "?quick=1" + ("수입".equals(kind) ? "&kind=%EC%88%98%EC%9E%85" : "") + "&t=" + System.currentTimeMillis();
        web.loadUrl(url);

        // One hand 제스처에서 손가락을 뗄 때 바깥 누름으로 잡혀 바로 닫히지 않게(업무 기록 앱과 같음)
        setFinishOnTouchOutside(false);
        root.postDelayed(() -> setFinishOnTouchOutside(true), 1000);
    }

    // 알림 읽기를 켜고 돌아오면 「켜기」 줄이 바로 사라지게
    @Override
    protected void onResume() {
        super.onResume();
        FinNotice.check(getApplicationContext());
        if (web != null) web.evaluateJavascript("window.renderPend&&renderPend()", null);
    }

    class Bridge {
        @JavascriptInterface
        public void close() { runOnUiThread(FinQuick.this::finish); }

        // ── 은행·카드 알림에서 온 「안 적은 것」(2026-11-16). 금액·이름은 주소에 싣지 않고 여기로만 넘긴다 ──
        /** 안 적은 것 목록: [{id, kind, amount, name, t}] */
        @JavascriptInterface
        public String pending() { return FinPending.listJson(getApplicationContext()); }

        /** 알림을 눌러 열렸으면 그 건의 번호, 아니면 "" */
        @JavascriptInterface
        public String picked() {
            long id = getIntent().getLongExtra(EXTRA_PENDING, 0);
            return id == 0 ? "" : String.valueOf(id);
        }

        /** 기록했거나 「안 함」: 그 건을 치운다 */
        @JavascriptInterface
        public void pendingDone(String id) {
            try { FinAsk.done(getApplicationContext(), Long.parseLong(id)); } catch (Exception ignored) {}
        }

        /** on · other(다른 기록 앱이 읽는 중) · off */
        @JavascriptInterface
        public String noticeState() { return FinNotice.state(getApplicationContext()); }

        @JavascriptInterface
        public void noticeSetup() { runOnUiThread(() -> FinNoticeSetup.show(FinQuick.this)); }
    }
}
