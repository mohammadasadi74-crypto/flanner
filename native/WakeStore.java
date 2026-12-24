package ir.flicker.flanner;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** ذخیره و زمان‌بندی هشدارهای «بیدارباش» با AlarmManager.setAlarmClock (دقیق، مستقل از بستن برنامه). */
public class WakeStore {
    static final String PREF = "flanner_wake";

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static int flags() {
        int fl = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
        return fl;
    }

    static PendingIntent pi(Context c, int id, String title, String text, long at) {
        Intent i = new Intent(c, WakeReceiver.class);
        i.setAction("ir.flicker.flanner.WAKE");
        i.setData(Uri.parse("flanner://wake/" + id));
        i.putExtra("id", id);
        i.putExtra("title", title);
        i.putExtra("text", text);
        i.putExtra("at", at);
        return PendingIntent.getBroadcast(c, id, i, flags());
    }

    static PendingIntent showPi(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (i == null) i = new Intent();
        return PendingIntent.getActivity(c, 0, i, flags());
    }

    static void setOne(Context c, int id, long at, String title, String text) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi(c)), pi(c, id, title, text, at));
    }

    static void cancelOne(Context c, int id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = pi(c, id, "", "", 0);
        am.cancel(p);
        p.cancel();
    }

    static synchronized void reschedule(Context c) {
        SharedPreferences s = sp(c);
        try {
            JSONArray old = new JSONArray(s.getString("ids", "[]"));
            for (int k = 0; k < old.length(); k++) cancelOne(c, old.getInt(k));
        } catch (Exception e) { /* ignore */ }
        JSONArray ids = new JSONArray();
        long now = System.currentTimeMillis();
        try {
            JSONArray l = new JSONArray(s.getString("list", "[]"));
            for (int k = 0; k < l.length(); k++) {
                JSONObject o = l.getJSONObject(k);
                long at = o.optLong("at", 0);
                int id = o.optInt("id", 0);
                if (id <= 0 || at <= now + 2000) continue;
                setOne(c, id, at, o.optString("title", ""), o.optString("text", ""));
                ids.put(id);
            }
        } catch (Exception e) { /* ignore */ }
        s.edit().putString("ids", ids.toString()).apply();
    }

    static int snoozeMin(Context c) { return WakeLogic.clampMin(sp(c).getInt("min", 10)); }

    static String optVol(Context c) { return sp(c).getString("vol", "snooze"); }

    static String optPwr(Context c) { return sp(c).getString("pwr", "snooze"); }

    private static long lastKey = 0;

    /** جلوگیری از اثر دوباره‌ی یک فشار دکمه (دو مسیر: اکتیویتی و MediaSession). */
    static synchronized boolean keyOk() {
        long n = System.currentTimeMillis();
        if (!WakeLogic.debounceOk(n, lastKey)) return false;
        lastKey = n;
        return true;
    }

    static void snooze(Context c, String title, String text, int min) {
        long at = System.currentTimeMillis() + min * 60000L;
        int id = 1000000000 + (int) ((at / 60000L) % 900000000L);
        setOne(c, id, at, title == null ? "" : title, text == null ? "" : text);
    }
}
