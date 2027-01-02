package app.recordkit.fin;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import java.util.Calendar;

// 밤 9시에 하루 한 번 「안 적은 것 ○개」(2027-01-02 룡 「고쳐 줘」: 결제 순간의 「기록할까요?」는 넘기게 되고, 넘기면 다시 묻지 않았다).
// 남은 것이 있을 때만 뜬다. 예약이 늦거나 빠져도 9시 뒤에 아무 알림이나 오면(FinNotice) 그때 묻는다.
final class FinNight {
    private FinNight() {}

    static final String NIGHT = "app.recordkit.fin.NIGHT";
    static final int HOUR = 21;
    private static final String CH = "fin_night";

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("fin_night", Context.MODE_PRIVATE); }

    /** 다음 밤 9시 */
    static long nextAt(long now) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        k.set(Calendar.HOUR_OF_DAY, HOUR);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        if (k.getTimeInMillis() <= now) k.add(Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    /** 오늘 몫을 물을 때인가: 밤 9시가 지났고 오늘 아직 안 봤다 */
    static boolean due(long now, int lastDay) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        return k.get(Calendar.HOUR_OF_DAY) >= HOUR && day(now) != lastDay;
    }

    static int day(long now) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        return k.get(Calendar.YEAR) * 1000 + k.get(Calendar.DAY_OF_YEAR);
    }

    /** 다음 밤 9시를 예약한다. 여러 번 불러도 예약은 하나다 */
    static void arm(Context c) {
        try {
            PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, FinAsk.class).setAction(NIGHT),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt(System.currentTimeMillis()), pi);
        } catch (Exception ignored) {}
    }

    /** 밤 9시가 지났으면 오늘 한 번 묻는다. 남은 것이 없으면 조용히 넘어간다 */
    static synchronized void tick(Context c) {
        try {
            long now = System.currentTimeMillis();
            if (!due(now, sp(c).getInt("day", 0))) return;
            // 재정 기록 앱과 라이프 RPG가 둘 다 켜져 있으면 라이프 RPG만 묻는다(FinNotice와 같은 기준)
            if (!FinNotice.enabledIn(c, c.getPackageName())) return;
            if (!FinNotice.RPG.equals(c.getPackageName()) && FinNotice.enabledIn(c, FinNotice.RPG)) return;
            sp(c).edit().putInt("day", day(now)).apply();
            int n = FinPending.count(c);
            if (n > 0) show(c, n);
        } catch (Exception ignored) {}
    }

    private static void show(Context c, int n) {
        Class<?> quick = FinAsk.quickClass(c);
        if (quick == null) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "밤 9시 안 적은 것", NotificationManager.IMPORTANCE_HIGH));
        Intent open = FinWidget.quickIntent(c, quick.asSubclass(FinQuick.class), "지출").setData(Uri.parse("finnight:list"));
        PendingIntent tap = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(CH, 1, new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.fin_ic_ask)
                .setContentTitle("안 적은 것 " + n + "개")
                .setContentText("눌러서 하나씩 적거나 지워 주세요")
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }

    /** 다 치웠으면 떠 있는 밤 알림도 내린다 */
    static void clearIfDone(Context c) {
        try { if (FinPending.count(c) == 0) c.getSystemService(NotificationManager.class).cancel(CH, 1); } catch (Exception ignored) {}
    }
}
