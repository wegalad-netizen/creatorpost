package com.creatorpost;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TimingActivity extends Activity {

    private static final int REQ_NOTIF = 20;

    private static final String[] BUCKETS = {
            "Night (23\u20135)",
            "Morning (6\u201310)",
            "Midday (11\u201314)",
            "Afternoon (15\u201318)",
            "Evening (19\u201322)"
    };

    private Store store;
    private TextView stats;
    private TextView nowStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timing);
        store = new Store(this);
        stats = findViewById(R.id.personal_stats);
        nowStatus = findViewById(R.id.now_status);
        findViewById(R.id.btn_remind).setOnClickListener(v -> scheduleReminder());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateNowStatus();
        updateStats();
        updateGrowth();
    }

    private void updateGrowth() {
        List<Store.Entry> history = store.getHistory();
        java.util.Set<String> days = new java.util.HashSet<>();
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyyMMdd", Locale.US);
        Calendar now = Calendar.getInstance();
        int week = now.get(Calendar.WEEK_OF_YEAR);
        int year = now.get(Calendar.YEAR);
        int thisWeek = 0;
        for (Store.Entry e : history) {
            if (e.time <= 0) continue;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(e.time);
            days.add(fmt.format(c.getTime()));
            if (c.get(Calendar.WEEK_OF_YEAR) == week && c.get(Calendar.YEAR) == year) thisWeek++;
        }
        int streak = 0;
        Calendar walk = Calendar.getInstance();
        if (!days.contains(fmt.format(walk.getTime()))) walk.add(Calendar.DAY_OF_YEAR, -1);
        while (days.contains(fmt.format(walk.getTime()))) {
            streak++;
            walk.add(Calendar.DAY_OF_YEAR, -1);
        }
        TextView growth = findViewById(R.id.growth_stats);
        growth.setText(getString(R.string.growth_stats, streak, thisWeek));
    }

    // ---- 0 = low attention, 1 = ok, 2 = strong ----
    private int score(int hour, int dow) {
        boolean weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY;
        if (weekend) {
            if ((hour >= 9 && hour < 12) || (hour >= 19 && hour < 23)) return 2;
            if (hour >= 12 && hour < 19) return 1;
            return 0;
        }
        if ((hour >= 14 && hour < 18) || (hour >= 18 && hour < 22)) return 2;
        if ((hour >= 11 && hour < 14) || (hour >= 6 && hour < 11)) return 1;
        return 0;
    }

    private long nextGoodTime() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 7 * 24; i++) {
            c.add(Calendar.HOUR_OF_DAY, 1);
            if (score(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK)) == 2) {
                return c.getTimeInMillis();
            }
        }
        return System.currentTimeMillis() + 3600_000L;
    }

    private String formatTime(long millis) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(millis));
    }

    private void updateNowStatus() {
        Calendar c = Calendar.getInstance();
        int s = score(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK));
        if (s == 2) nowStatus.setText(R.string.now_good);
        else if (s == 1) nowStatus.setText(R.string.now_ok);
        else nowStatus.setText(getString(R.string.now_low, formatTime(nextGoodTime())));
    }

    private int bucket(int hour) {
        if (hour >= 23 || hour < 6) return 0;
        if (hour < 11) return 1;
        if (hour < 15) return 2;
        if (hour < 19) return 3;
        return 4;
    }

    private void updateStats() {
        List<Store.Entry> history = store.getHistory();
        long[] total = new long[5];
        int[] count = new int[5];
        int withViews = 0;
        for (Store.Entry e : history) {
            if (e.views <= 0 || e.time <= 0) continue;
            withViews++;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(e.time);
            int b = bucket(c.get(Calendar.HOUR_OF_DAY));
            total[b] += e.views;
            count[b]++;
        }
        if (withViews == 0) {
            stats.setText(R.string.stats_empty);
            return;
        }
        List<long[]> rows = new ArrayList<>();
        for (int b = 0; b < 5; b++) {
            if (count[b] == 0) continue;
            rows.add(new long[]{total[b] / count[b], b, count[b]});
        }
        rows.sort((a, b2) -> Long.compare(b2[0], a[0]));
        StringBuilder sb = new StringBuilder(getString(R.string.stats_heading)).append('\n');
        for (long[] r : rows) {
            int b = (int) r[1];
            int n = (int) r[2];
            sb.append(String.format(Locale.US, "\u2022 %s \u2014 avg %,d views (%d post%s)\n",
                    BUCKETS[b], r[0], n, n == 1 ? "" : "s"));
        }
        stats.setText(sb.toString().trim());
    }

    private void scheduleReminder() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        long when = nextGoodTime();
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(this, 0,
                new Intent(this, ReminderReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        Toast.makeText(this, getString(R.string.reminder_set, formatTime(when)), Toast.LENGTH_LONG).show();
    }
}
