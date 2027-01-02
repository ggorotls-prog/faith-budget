package app.recordkit.fin;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONObject;

// 은행·카드 알림 읽기(2026-11-16 룡: 「입금·출금 알림이 뜨면 기록할까요?를 넣어야 한다」. 카톡 기록 앱과 같은 「알림 읽기」).
// 읽기만 한다: 알림을 지우거나 누르지 않는다. 돈 알림이면 금액·종류·짧은 이름만 「안 적은 것」에 넣고 「기록할까요?」 알림을 띄운다.
// 재정 기록 앱과 라이프 RPG에 같이 들어간다(finkit manifest). 둘 다 켜져 있으면 라이프 RPG만 일한다(룡은 지갑을 거기서 쓴다).
public class FinNotice extends NotificationListenerService {
    static final String RPG = "app.liferpg";
    private static final long DAY = 24 * 3600_000L;
    private static volatile boolean connected;
    private static volatile long aliveAt;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("fin_notice", Context.MODE_PRIVATE); }

    // 알림 읽기가 살아 있던 마지막 시각(멈춤을 알아채고, 끊긴 동안 온 알림을 다시 보려고. 2026-12-23)
    private static void alive(Context c, long now) {
        if (Math.abs(now - aliveAt) < 60_000) return;
        aliveAt = now;
        sp(c).edit().putLong("alive", now).apply();
    }

    // 폰이 알림 읽기를 다시 붙였을 때: 끊긴 동안 와서 아직 떠 있는 은행·카드 알림을 마저 본다. 처음 켠 때는 옛 알림을 묻지 않는다
    @Override
    public void onListenerConnected() {
        connected = true;
        try {
            long last = sp(this).getLong("alive", 0);
            StatusBarNotification[] on = last > 0 ? getActiveNotifications() : null;
            if (on != null) for (StatusBarNotification n : on) if (n.getPostTime() > last) onNotificationPosted(n);
        } catch (Exception ignored) {}
        aliveAt = 0;
        alive(this, System.currentTimeMillis());
        FinAsk.clearStopped(this);
        FinNight.arm(this);   // 폰을 다시 켜면 예약이 사라지므로 알림 읽기가 붙을 때마다 다시 건다
        FinNight.tick(this);
    }

    @Override
    public void onListenerDisconnected() { connected = false; }

    /** 알림 읽기가 꺼졌거나 하루 넘게 멈췄으면 한 번 알린다. 앱을 열 때와 뒤에서 도는 확인 때 부른다(2026-12-23) */
    public static void check(Context c) {
        try {
            SharedPreferences p = sp(c);
            long now = System.currentTimeMillis();
            if (!enabledIn(c, c.getPackageName())) {
                if (p.getBoolean("on", false)) {
                    p.edit().remove("on").remove("alive").apply();
                    aliveAt = 0;
                    if ("off".equals(state(c))) FinAsk.stopped(c, "은행·카드 알림 읽기가 꺼졌어요", "이제 「기록할까요?」를 못 물어요. 눌러서 다시 켜 주세요");
                }
                return;
            }
            if (!p.getBoolean("on", false)) { p.edit().putBoolean("on", true).apply(); FinAsk.clearStopped(c); }
            if (connected) { alive(c, now); return; }
            try { requestRebind(new ComponentName(c, FinNotice.class)); } catch (Exception ignored) {}
            long last = p.getLong("alive", 0);
            if (last == 0) { p.edit().putLong("alive", now).apply(); return; }
            if (!RPG.equals(c.getPackageName()) && enabledIn(c, RPG)) return;   // 라이프 RPG가 읽는 중
            if (now - last > DAY && now - p.getLong("told", 0) > DAY) {
                p.edit().putLong("told", now).apply();
                FinAsk.stopped(c, "은행·카드 알림 읽기가 멈춘 것 같아요", "눌러서 「재정 기록」을 껐다가 다시 켜 주세요");
            }
        } catch (Exception ignored) {}
    }

    /** 「기록할까요?」 알림 칸만 꺼져 있나(알림 읽기는 켜져 있는데) */
    public static boolean askMuted(Context c) {
        try { return enabledIn(c, c.getPackageName()) && FinAsk.muted(c); } catch (Exception e) { return false; }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            String pkg = sbn.getPackageName();
            alive(this, System.currentTimeMillis());
            FinNight.tick(this);
            if (pkg == null || pkg.equals(getPackageName())) return;
            if (!RPG.equals(getPackageName()) && enabledIn(this, RPG)) return;   // 두 앱이 같은 알림을 두 번 묻지 않게
            Notification n = sbn.getNotification();
            if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || sbn.isOngoing()) return;
            Bundle x = n.extras;
            if (x == null) return;
            String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
            String text = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text.isEmpty()) text = str(x.getCharSequence(Notification.EXTRA_TEXT));
            if (!FinParse.fromMoneyApp(pkg, title)) return;
            FinParse.Hit h = FinParse.parse(title, text);
            if (h == null) return;
            if (!FinPending.firstTime(this, sbn.getKey() + "/" + (n.when > 0 ? n.when : sbn.getPostTime()) + "/" + h.amount)) return;
            // 카드 앱에서 온 알림이면 빠른 기록 창이 「💳 카드로 냄」을 미리 켠다(체크카드는 계좌에서 바로 나가므로 뺀다)
            boolean card = "지출".equals(h.kind) && pkg.toLowerCase(java.util.Locale.ROOT).contains("card") && !(title + text).contains("체크");
            JSONObject it = FinPending.add(this, h, sbn.getPostTime(), card);
            if (it == null) return;
            FinAsk.show(this, it);
            FinWidget.refresh(this);
        } catch (Exception ignored) {}
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString(); }

    /** 그 앱(패키지)의 이 알림 읽기가 켜져 있나 */
    static boolean enabledIn(Context c, String pkg) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(pkg + "/" + FinNotice.class.getName());
    }

    /** 빠른 기록 창이 보는 상태: on(이 앱이 읽는 중) · other(다른 기록 앱이 읽는 중) · off */
    static String state(Context c) {
        if (enabledIn(c, c.getPackageName())) return "on";
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains("/" + FinNotice.class.getName()) ? "other" : "off";
    }
}
