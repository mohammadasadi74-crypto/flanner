package ir.flicker.flanner;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.Build;
import android.os.Bundle;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** ویجت: کل ظاهر روی تصویر کشیده می‌شود تا فونت و تم برنامه عیناً بیاید. */
public class FlannerWidget extends AppWidgetProvider {
    static final String TICK = "ir.flicker.flanner.WG_TICK";
    private static final Class<?>[] KINDS = {FlannerWidgetSmall.class, FlannerWidget.class, FlannerWidgetLarge.class};

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("flanner_wg", Context.MODE_PRIVATE); }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) refresh(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    private static int rid(Context c, String n, String t) { return c.getResources().getIdentifier(n, t, c.getPackageName()); }

    private static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        boolean any = false;
        for (int k = 0; k < KINDS.length; k++) {
            for (int id : m.getAppWidgetIds(new ComponentName(c, KINDS[k]))) {
                any = true;
                try { draw(c, m, id, k); } catch (Exception e) { android.util.Log.e("FlannerWidget", "draw", e); }
            }
        }
        if (!any) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent tick = PendingIntent.getBroadcast(c, 75, new Intent(c, FlannerWidget.class).setAction(TICK), flags());
        long next = (System.currentTimeMillis() / 60000 + 1) * 60000;
        try { am.setExact(AlarmManager.RTC, next, tick); } catch (Exception e) { am.set(AlarmManager.RTC, next, tick); }
    }

    private static int color(JSONObject p, String k, int d) {
        String s = p == null ? "" : p.optString(k);
        try {
            if (s.startsWith("#")) return Color.parseColor(s);
            String[] a = s.substring(s.indexOf('(') + 1, s.indexOf(')')).split(",");
            return Color.argb(a.length > 3 ? Math.round(Float.parseFloat(a[3].trim()) * 255) : 255,
                    Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim()));
        } catch (Exception e) { return d; }
    }

    private static int alpha(int col, int a) { return (col & 0x00FFFFFF) | (a << 24); }

    /* ---- قلم‌ها ---- */
    private static Canvas cv;
    private static Typeface reg, bold;
    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static void box(float l, float t, float r, float b, float rad, int col) {
        fill.setShader(null);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(col);
        cv.drawRoundRect(new RectF(l, t, r, b), rad, rad, fill);
    }

    /** align: RIGHT یعنی x لبهٔ راست متن است. */
    private static void text(String s, float x, float y, float size, int col, boolean b, Paint.Align align, float max) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(b ? bold : reg);
        p.setTextSize(size);
        p.setColor(col);
        p.setTextAlign(align);
        String cut = TextUtils.ellipsize(s, p, Math.max(10, max), TextUtils.TruncateAt.END).toString();
        cv.drawText(cut, x, y, p);
    }

    private static String clock(long t) { return WakeLogic.fa(new SimpleDateFormat("HH:mm", Locale.US).format(new Date(t))); }

    private static String left(long ms) {
        long m = Math.max(1, (ms + 59999) / 60000), h = m / 60;
        String s = h >= 24 ? (h / 24) + " روز" : h > 0 ? h + " ساعت" + (m % 60 > 0 ? " و " + m % 60 + " دقیقه" : "") : m + " دقیقه";
        return WakeLogic.fa(s);
    }

    private static String kind(JSONObject e) {
        String k = e.optString("k");
        return "p".equals(k) ? "اذان" : "r".equals(k) ? "روتین" : "کار";
    }

    private static void draw(Context c, AppWidgetManager m, int id, int k) throws Exception {
        Bundle o = m.getAppWidgetOptions(id);
        int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (w <= 0) w = k == 0 ? 150 : 300;
        if (h <= 0) h = k == 2 ? 300 : 150;
        int size = w < 220 && h < 240 ? 0 : h >= 240 ? 2 : 1;
        float s = Math.min(c.getResources().getDisplayMetrics().density, 2.6f);
        Bitmap bmp = Bitmap.createBitmap(Math.round(w * s), Math.round(h * s), Bitmap.Config.ARGB_8888);
        cv = new Canvas(bmp);
        cv.scale(s, s);
        if (reg == null) {
            reg = Typeface.createFromAsset(c.getAssets(), "fonts/vazirmatn-regular.ttf");
            bold = Typeface.createFromAsset(c.getAssets(), "fonts/vazirmatn-bold.ttf");
        }

        JSONObject data = new JSONObject(sp(c).getString("data", "{}"));
        JSONObject pal = data.optJSONObject("pal");
        boolean auto = pal == null || pal.optBoolean("auto", true);
        boolean night = auto ? (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                : "dark".equals(pal.optString("cur"));
        boolean glass = pal == null || pal.optBoolean("glass", true);
        JSONObject p = pal == null ? null : pal.optJSONObject(night ? "dark" : "light");
        int bg = color(p, "bg", night ? 0xFF10181D : 0xFFEEF4F5), cd = color(p, "cd", night ? 0xFF1A252B : 0xFFFFFFFF),
                tx = color(p, "tx", night ? 0xFFEAF2F4 : 0xFF14232A), mu = color(p, "mu", night ? 0xFF9DB0B8 : 0xFF51666F),
                ac = color(p, "ac", night ? 0xFF5AD3D5 : 0xFF0B7C80), onac = color(p, "onac", night ? 0xFF052224 : 0xFFFFFFFF);
        int edge = night ? 0x38FFFFFF : glass ? 0xCCFFFFFF : 0x22000000;
        int panel = glass ? alpha(cd, night ? 0x8C : 0xA6) : cd;

        box(0, 0, w, h, 26, bg);
        if (glass) {
            fill.setShader(new RadialGradient(w * 0.95f, 0, w * 0.75f, alpha(ac, 0x66), alpha(ac, 0), Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(0, 0, w, h), 26, 26, fill);
            fill.setShader(new RadialGradient(0, h, w * 0.7f, 0x557A5CE0, 0x007A5CE0, Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(0, 0, w, h), 26, 26, fill);
        }
        fill.setShader(null);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(1);
        fill.setColor(edge);
        cv.drawRoundRect(new RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), 26, 26, fill);

        long now = System.currentTimeMillis();
        List<JSONObject> ev = new ArrayList<>();
        JSONArray a = data.optJSONArray("ev");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e != null && e.optLong("t") > now) ev.add(e);
        }
        Collections.sort(ev, new Comparator<JSONObject>() {
            public int compare(JSONObject x, JSONObject y) { return Long.compare(x.optLong("t"), y.optLong("t")); }
        });
        String date = "فلنر";
        JSONArray days = data.optJSONArray("days");
        for (int i = 0; days != null && i < days.length(); i++)
            if (days.optJSONObject(i).optLong("t") <= now) date = days.optJSONObject(i).optString("l");

        float R = w - 14, L = 14;
        if (ev.isEmpty()) {
            text("برای دریافت برنامه", w / 2f, h / 2f - 4, 13, tx, true, Paint.Align.CENTER, w - 24);
            text("فلنر را باز کنید", w / 2f, h / 2f + 18, 13, mu, false, Paint.Align.CENTER, w - 24);
        } else if (size == 0) {
            JSONObject e = ev.get(0);
            text(kind(e), R, 26, 12, ac, true, Paint.Align.RIGHT, w - 70);
            text(clock(e.optLong("t")), L, 26, 12, mu, false, Paint.Align.LEFT, 50);
            text(e.optString("n"), R, h * 0.5f, 17, tx, true, Paint.Align.RIGHT, w - 28);
            text(left(e.optLong("t") - now), R, h - 36, 20, ac, true, Paint.Align.RIGHT, w - 28);
            text("دیگر", R, h - 14, 12, mu, false, Paint.Align.RIGHT, w - 28);
        } else {
            text(date, R, 26, 13, tx, true, Paint.Align.RIGHT, w - 90);
            text(clock(now), L, 26, 12, mu, false, Paint.Align.LEFT, 60);
            float top = 36, bottom = h - 52;
            List<JSONObject> rows = new ArrayList<>();
            if (size == 1) {
                for (String kk : new String[]{"p", "r", "t"})
                    for (JSONObject e : ev) if (kk.equals(e.optString("k"))) { rows.add(e); break; }
            } else {
                JSONObject hero = ev.get(0);
                box(10, top, w - 10, top + 76, 18, panel);
                text(kind(hero) + " بعدی", R - 8, top + 22, 12, ac, true, Paint.Align.RIGHT, w / 2f);
                text(hero.optString("n"), R - 8, top + 48, 19, tx, true, Paint.Align.RIGHT, w * 0.55f);
                text(left(hero.optLong("t") - now) + " دیگر", R - 8, top + 68, 12, mu, false, Paint.Align.RIGHT, w * 0.6f);
                text(clock(hero.optLong("t")), L + 10, top + 50, 26, ac, true, Paint.Align.LEFT, 100);
                top += 84;
                for (int i = 1; i < ev.size() && rows.size() < (int) ((bottom - top) / 30); i++) rows.add(ev.get(i));
            }
            float rh = rows.isEmpty() ? 0 : Math.min((bottom - top) / rows.size(), 34);
            for (int i = 0; i < rows.size(); i++) {
                JSONObject e = rows.get(i);
                float y = top + i * rh;
                box(10, y + 1.5f, w - 10, y + rh - 1.5f, 12, panel);
                float base = y + rh / 2 + 4.5f;
                box(R - 9, y + rh / 2 - 3, R - 3, y + rh / 2 + 3, 3, ac);
                text(e.optString("n"), R - 16, base, 13, tx, false, Paint.Align.RIGHT, w * 0.5f);
                text(clock(e.optLong("t")), L + 8, base, 13, ac, true, Paint.Align.LEFT, 46);
                if (w >= 260) text(left(e.optLong("t") - now), L + 60, base, 11, mu, false, Paint.Align.LEFT, w * 0.28f);
            }
        }

        boolean bar = size > 0;
        if (bar) {
            String[] labels = {"+ کار", "+ یادداشت", "تمرکز"};
            float bw = (w - 20) / 3f;
            for (int i = 0; i < 3; i++) {
                float r = w - 10 - i * bw;
                box(r - bw + 3, h - 46, r - 3, h - 10, 18, i == 0 ? ac : alpha(ac, night ? 0x33 : 0x26));
                text(labels[i], r - bw / 2, h - 23.5f, 13, i == 0 ? onac : night ? ac : tx, true, Paint.Align.CENTER, bw - 10);
            }
        }

        RemoteViews v = new RemoteViews(c.getPackageName(), rid(c, "flanner_wg", "layout"));
        v.setImageViewBitmap(rid(c, "img", "id"), bmp);
        v.setViewVisibility(rid(c, "bar", "id"), bar ? View.VISIBLE : View.GONE);
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open != null) v.setOnClickPendingIntent(rid(c, "root", "id"), PendingIntent.getActivity(c, 70, open, flags()));
        String[] acts = {"task", "note", "focus"};
        for (int i = 0; i < 3; i++) {
            Intent x = new Intent(c, WidgetActionActivity.class).putExtra("a", acts[i]).setAction("wg." + acts[i]);
            x.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(rid(c, "b_" + acts[i], "id"), PendingIntent.getActivity(c, 71 + i, x, flags()));
        }
        m.updateAppWidget(id, v);
    }
}
