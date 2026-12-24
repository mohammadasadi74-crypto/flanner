package ir.flicker.flanner;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** ویجت صفحهٔ اصلی: اذان، روتین و کار بعدی. */
public class FlannerWidget extends AppWidgetProvider {
    static final String TICK = "ir.flicker.flanner.WG_TICK";

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("flanner_wg", Context.MODE_PRIVATE); }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) refresh(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    private static int id(Context c, String name, String type) {
        return c.getResources().getIdentifier(name, type, c.getPackageName());
    }

    private static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        ComponentName me = new ComponentName(c, FlannerWidget.class);
        if (m.getAppWidgetIds(me).length == 0) return;
        RemoteViews v = new RemoteViews(c.getPackageName(), id(c, "flanner_wg", "layout"));
        long now = System.currentTimeMillis(), soonest = now + 6 * 3600000L;
        JSONArray l;
        try { l = new JSONArray(sp(c).getString("list", "[]")); } catch (Exception e) { l = new JSONArray(); }
        for (String k : new String[]{"p", "r", "t"}) {
            JSONObject best = null;
            for (int j = 0; j < l.length(); j++) {
                JSONObject o = l.optJSONObject(j);
                if (o == null || !k.equals(o.optString("k")) || o.optLong("t") <= now) continue;
                if (best == null || o.optLong("t") < best.optLong("t")) best = o;
            }
            int name = id(c, "n_" + k, "id"), ch = id(c, "c_" + k, "id");
            if (best == null) {
                v.setTextViewText(name, "—");
                v.setViewVisibility(ch, android.view.View.GONE);
                continue;
            }
            long at = best.optLong("t");
            soonest = Math.min(soonest, at);
            String hm = WakeLogic.fa(new SimpleDateFormat("HH:mm", Locale.US).format(new Date(at)));
            v.setTextViewText(name, best.optString("n") + "  " + hm);
            if (Build.VERSION.SDK_INT >= 24) {
                v.setViewVisibility(ch, android.view.View.VISIBLE);
                v.setChronometer(ch, SystemClock.elapsedRealtime() + (at - now), null, true);
                v.setChronometerCountDown(ch, true);
            } else v.setViewVisibility(ch, android.view.View.GONE);
        }
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open != null) v.setOnClickPendingIntent(id(c, "root", "id"), PendingIntent.getActivity(c, 70, open, flags()));
        String[] acts = {"task", "note", "focus"};
        for (int j = 0; j < acts.length; j++) {
            Intent a = new Intent(c, WidgetActionActivity.class).putExtra("a", acts[j]).setAction("wg." + acts[j]);
            a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(id(c, "b_" + acts[j], "id"), PendingIntent.getActivity(c, 71 + j, a, flags()));
        }
        m.updateAppWidget(me, v);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent tick = PendingIntent.getBroadcast(c, 75, new Intent(c, FlannerWidget.class).setAction(TICK), flags());
        try { am.setExact(AlarmManager.RTC, soonest + 1000, tick); } catch (Exception e) { am.set(AlarmManager.RTC, soonest + 1000, tick); }
    }
}
