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
    static final String TICK = "ir.flicker.flanner.WG_TICK", ITEM = "ir.flicker.flanner.WG_ITEM";
    private static final Class<?>[] KINDS = {FlannerWidget.class, FlannerWidgetLarge.class};

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("flanner_wg", Context.MODE_PRIVATE); }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ITEM.equals(a)) {
            toggle(c, i.getStringExtra("id"), i.getStringExtra("d"));
            refresh(c);
        }
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) refresh(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    static JSONArray queue(Context c) {
        try { return new JSONArray(sp(c).getString("q", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private static synchronized void toggle(Context c, String id, String d) {
        JSONArray q = queue(c), out = new JSONArray();
        boolean had = false;
        for (int i = 0; i < q.length(); i++) {
            JSONObject o = q.optJSONObject(i);
            if (o.optString("id").equals(id) && o.optString("d").equals(d)) had = true;
            else out.put(o);
        }
        if (!had) try {
            out.put(new JSONObject().put("id", id).put("d", d).put("at", System.currentTimeMillis()));
        } catch (Exception e) { return; }
        sp(c).edit().putString("q", out.toString()).apply();
    }

    /** زمان تیک‌خوردن؛ صفر یعنی تیک ندارد. */
    private static long tickedAt(JSONArray q, JSONObject e) {
        for (int i = 0; i < q.length(); i++) {
            JSONObject o = q.optJSONObject(i);
            if (o.optString("id").equals(e.optString("id")) && o.optString("d").equals(e.optString("d"))) return o.optLong("at");
        }
        return 0;
    }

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
        return "p".equals(k) ? "اوقات" : "r".equals(k) ? "روتین" : "کار";
    }

    private static float S;

    private static Bitmap canvas(float w, float h) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * S)), Math.max(1, Math.round(h * S)), Bitmap.Config.ARGB_8888);
        cv = new Canvas(b);
        cv.scale(S, S);
        return b;
    }

    private static Path round(RectF r, float rad) {
        Path p = new Path();
        p.addRoundRect(r, rad, rad, Path.Direction.CW);
        return p;
    }

    /** معادل inset box-shadow در CSS؛ داخل ناحیهٔ بریده‌شده صدا زده می‌شود. */
    private static void inset(RectF r, float dx, float dy, float blur, float spread, int col) {
        RectF in = new RectF(r.left + dx + spread, r.top + dy + spread, r.right + dx - spread, r.bottom + dy - spread);
        Path p = new Path();
        p.addRect(r.left - 30, r.top - 30, r.right + 30, r.bottom + 30, Path.Direction.CW);
        p.addRoundRect(in, Math.max(0, in.height() / 2), Math.max(0, in.height() / 2), Path.Direction.CW);
        p.setFillType(Path.FillType.EVEN_ODD);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(col);
        if (blur > 0) q.setMaskFilter(new BlurMaskFilter(blur / 2, BlurMaskFilter.Blur.NORMAL));
        cv.drawPath(p, q);
    }

    private static float num(JSONObject p, String k, float d) {
        try { return Float.parseFloat(p.optString(k)); } catch (Exception e) { return d; }
    }

    private static int white(float a) { return alpha(0xFFFFFF, Math.round(a * 255)); }

    @SuppressWarnings("deprecation")
    private static void button(RectF r, String label, boolean main, boolean glass, boolean night, JSONObject pal, int ac, int onac, int cd, int tx) {
        float rad = r.height() / 2;
        Path shape = round(r, rad);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (!glass) {
            p.setColor(main ? ac : cd);
            cv.drawPath(shape, p);
            text(label, r.centerX(), r.centerY() + 4.5f, 13, main ? onac : tx, true, Paint.Align.CENTER, r.width() - 8);
            return;
        }
        int gel = ac;
        float gt = 0.95f, gm = 0.82f, gb = 0.9f;
        if (pal != null) {
            String[] c = pal.optString("gel").split(",");
            if (c.length == 3) try { gel = Color.rgb(Integer.parseInt(c[0].trim()), Integer.parseInt(c[1].trim()), Integer.parseInt(c[2].trim())); } catch (Exception e) { /* ac */ }
            gt = num(pal, "gelt", gt);
            gm = num(pal, "gelm", gm);
            gb = num(pal, "gelb", gb);
        }
        /* سایهٔ بیرونی */
        cv.save();
        cv.clipPath(shape, Region.Op.DIFFERENCE);
        p.setColor(main ? alpha(gel, 0x99) : night ? 0x8C000000 : 0x4D4C4280);
        p.setMaskFilter(new BlurMaskFilter(7, BlurMaskFilter.Blur.NORMAL));
        cv.drawRoundRect(new RectF(r.left + 5, r.top + 7, r.right - 1, r.bottom + 4), rad, rad, p);
        cv.restore();
        p.setMaskFilter(null);
        cv.save();
        cv.clipPath(shape);
        if (main) {
            p.setShader(new LinearGradient(0, r.top, 0, r.bottom, new int[]{alpha(gel, Math.round(gt * 255)), alpha(gel, Math.round(gm * 255)), alpha(gel, Math.round(gb * 255))}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            cv.drawRect(r, p);
            p.setShader(new RadialGradient(r.left + r.width() * .14f, r.top, r.width() * .62f, white(.5f), white(0), Shader.TileMode.CLAMP));
            cv.drawRect(r, p);
        } else {
            p.setColor(white(night ? .08f : .22f));
            cv.drawRect(r, p);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(r.left + r.width() * .3f, r.top, r.right - r.width() * .3f, r.bottom,
                    new int[]{white(night ? .16f : .6f), white(night ? .03f : .1f), white(0), white(night ? .06f : .2f)}, new float[]{0, .36f, .58f, 1}, Shader.TileMode.CLAMP));
            cv.drawRect(r, p);
        }
        inset(r, 0, 0, 0, 1.5f, white(main ? .42f : night ? .2f : .7f));
        inset(r, 0, 3, 4, -1, white(main ? .65f : night ? .28f : .8f));
        inset(r, 0, -4, 5, -2, white(main ? .75f : night ? .26f : .95f));
        inset(r, 3, 0, 6, -4, white(night ? .16f : .55f));
        inset(r, -3, 0, 6, -4, white(night ? .16f : .55f));
        inset(r, 2, 2, 1, -1, 0x40FF96D2);
        inset(r, -2, -2, 1, -1, 0x4D78C8FF);
        cv.restore();
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1);
        edge.setColor(night ? 0x59000000 : 0x266E64AA);
        cv.drawPath(shape, edge);
        if (main) text(label, r.centerX(), r.centerY() + 5.5f, 13, 0x59003C46, true, Paint.Align.CENTER, r.width() - 8);
        text(label, r.centerX(), r.centerY() + 4.5f, 13, main ? 0xFFFFFFFF : tx, true, Paint.Align.CENTER, r.width() - 8);
    }

    private static void draw(Context c, AppWidgetManager m, int id, int k) throws Exception {
        Bundle o = m.getAppWidgetOptions(id);
        int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (Build.VERSION.SDK_INT >= 31) {
            java.util.ArrayList<android.util.SizeF> sizes = o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            if (sizes != null && !sizes.isEmpty()) {
                android.util.SizeF best = sizes.get(0);
                for (android.util.SizeF z : sizes) if (z.getWidth() < best.getWidth()) best = z;
                w = Math.round(best.getWidth());
                h = Math.round(best.getHeight());
            }
        }
        if (w <= 0) w = 300;
        if (h <= 0) h = k == 1 ? 300 : 160;
        boolean large = h >= 240, head = h >= 170;
        S = Math.min(c.getResources().getDisplayMetrics().density, 2.4f);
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
                ac = color(p, "ac", night ? 0xFF5AD3D5 : 0xFF0B7C80), onac = color(p, "onac", night ? 0xFF052224 : 0xFFFFFFFF),
                am = color(p, "am", night ? 0xFFE6A93A : 0xFF9A6500);
        int panel = glass ? alpha(cd, night ? 0x8C : 0xA6) : cd;
        String pkg = c.getPackageName();
        RemoteViews v = new RemoteViews(pkg, rid(c, "flanner_wg", "layout"));

        /* زمینه */
        Bitmap back = canvas(w, h);
        box(0, 0, w, h, 26, bg);
        RectF all = new RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f);
        if (glass) {
            fill.setShader(new RadialGradient(w * 0.95f, 0, w * 0.75f, alpha(ac, 0x66), alpha(ac, 0), Shader.TileMode.CLAMP));
            cv.drawRoundRect(all, 26, 26, fill);
            fill.setShader(new RadialGradient(0, h, w * 0.7f, 0x557A5CE0, 0x007A5CE0, Shader.TileMode.CLAMP));
            cv.drawRoundRect(all, 26, 26, fill);
        }
        fill.setShader(null);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(1);
        fill.setColor(night ? 0x38FFFFFF : glass ? 0xCCFFFFFF : 0x22000000);
        cv.drawRoundRect(all, 26, 26, fill);
        v.setImageViewBitmap(rid(c, "img", "id"), back);

        /* داده */
        long now = System.currentTimeMillis();
        String date = "فلنر", today = "", occ = "";
        boolean holiday = false;
        JSONArray days = data.optJSONArray("days");
        for (int i = 0; days != null && i < days.length(); i++) {
            JSONObject x = days.optJSONObject(i);
            if (x.optLong("t") <= now) { date = x.optString("l"); today = x.optString("d"); occ = x.optString("m"); holiday = x.optBoolean("h"); }
        }
        JSONArray q = queue(c), a = data.optJSONArray("ev");
        List<JSONObject> prayers = new ArrayList<>(), items = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if ("p".equals(e.optString("k"))) {
                if (e.optLong("t") > now) prayers.add(e);
            } else if (today.equals(e.optString("d"))) {
                long at = tickedAt(q, e);
                if (at == 0 || now - at < 60000) items.add(e);
            }
        }
        Comparator<JSONObject> byTime = new Comparator<JSONObject>() {
            public int compare(JSONObject x, JSONObject y) {
                long i = x.optLong("t"), j = y.optLong("t");
                return Long.compare(i == 0 ? Long.MAX_VALUE : i, j == 0 ? Long.MAX_VALUE : j);
            }
        };
        Collections.sort(prayers, byTime);
        Collections.sort(items, byTime);

        /* سرتیتر */
        v.setViewVisibility(rid(c, "head", "id"), head ? View.VISIBLE : View.GONE);
        float headH = !head ? 6 : occ.isEmpty() ? 30 : 46;
        if (head) {
            Bitmap hb = canvas(w, headH);
            if (!occ.isEmpty()) text(occ, w - 16, 40, 11, holiday ? color(p, "bad", 0xFFE5737A) : am, false, Paint.Align.RIGHT, w - 32);
            text(date, w - 16, 21, 13, tx, true, Paint.Align.RIGHT, w - 90);
            text(clock(now), 16, 21, 12, mu, false, Paint.Align.LEFT, 60);
            v.setImageViewBitmap(rid(c, "head", "id"), hb);
        }

        /* ردیف‌ها */
        float rw = w - 20, area = h - headH - 50 - (large && !prayers.isEmpty() ? 82 : 0);
        List<JSONObject> rows = new ArrayList<>();
        if (!large) {
            if (!prayers.isEmpty()) rows.add(prayers.get(0));
            for (String kk : new String[]{"r", "t"})
                for (JSONObject e : items) if (kk.equals(e.optString("k"))) { rows.add(e); break; }
            for (int i = 0; i < items.size() && rows.size() < 3; i++) if (!rows.contains(items.get(i))) rows.add(items.get(i));
        } else {
            rows.addAll(items);
            for (int i = 1; i < prayers.size(); i++) rows.add(prayers.get(i));
        }
        int box = rid(c, "rows", "id");
        v.removeAllViews(box);
        if (!head && !occ.isEmpty()) {
            Bitmap ob = canvas(rw, 18);
            text(occ, rw - 6, 13, 11, holiday ? color(p, "bad", 0xFFE5737A) : am, false, Paint.Align.RIGHT, rw - 12);
            RemoteViews line = new RemoteViews(pkg, rid(c, "flanner_wg_hero", "layout"));
            line.setImageViewBitmap(rid(c, "ri", "id"), ob);
            v.addView(box, line);
            area -= 18;
        }
        int max = Math.max(1, (int) (area / 31));
        while (rows.size() > max) rows.remove(rows.size() - 1);
        if (large && !prayers.isEmpty()) {
            JSONObject e = prayers.get(0);
            Bitmap hb = canvas(rw, 76);
            box(0, 2, rw, 74, 18, panel);
            box(rw - 6, 16, rw - 2, 60, 2, am);
            text("وقت بعدی", rw - 16, 24, 12, am, true, Paint.Align.RIGHT, rw / 2);
            text(e.optString("n"), rw - 16, 49, 19, tx, true, Paint.Align.RIGHT, rw * 0.55f);
            text(left(e.optLong("t") - now) + " دیگر", rw - 16, 68, 12, mu, false, Paint.Align.RIGHT, rw * 0.6f);
            text(clock(e.optLong("t")), 14, 49, 26, am, true, Paint.Align.LEFT, 100);
            RemoteViews hero = new RemoteViews(pkg, rid(c, "flanner_wg_hero", "layout"));
            hero.setImageViewBitmap(rid(c, "ri", "id"), hb);
            v.addView(box, hero);
        }
        float rh = 32;
        for (int i = 0; i < rows.size(); i++) {
            JSONObject e = rows.get(i);
            boolean pr = "p".equals(e.optString("k")), done = !pr && tickedAt(q, e) > 0;
            long at = e.optLong("t");
            Bitmap rb = canvas(rw, rh);
            box(0, 1.5f, rw, rh - 1.5f, 12, pr ? alpha(am, 0x30) : panel);
            float cy = rh / 2, base = cy + 4.5f, cx = rw - 17;
            if (pr) box(cx - 4, cy - 4, cx + 4, cy + 4, 4, am);
            else {
                fill.setShader(null);
                fill.setStyle(done ? Paint.Style.FILL : Paint.Style.STROKE);
                fill.setStrokeWidth(1.8f);
                fill.setColor(ac);
                cv.drawCircle(cx, cy, 8.5f, fill);
                if (done) text("✓", cx, cy + 4, 12, onac, true, Paint.Align.CENTER, 20);
            }
            text(e.optString("n"), rw - 34, base, 13, pr ? am : done ? mu : tx, pr, Paint.Align.RIGHT, rw * 0.5f);
            if (at > 0) text(clock(at), 10, base, 13, pr ? am : ac, true, Paint.Align.LEFT, 46);
            if (at > 0 && rw >= 240) text(at > now ? left(at - now) : "گذشته", 60, base, 11, mu, false, Paint.Align.LEFT, rw * 0.28f);
            RemoteViews row = new RemoteViews(pkg, rid(c, "flanner_wg_row", "layout"));
            row.setImageViewBitmap(rid(c, "ri", "id"), rb);
            if (!pr) {
                Intent tick = new Intent(c, FlannerWidget.class).setAction(ITEM).putExtra("id", e.optString("id")).putExtra("d", e.optString("d"));
                tick.setData(android.net.Uri.parse("flanner://tick/" + e.optString("id") + "/" + e.optString("d")));
                row.setOnClickPendingIntent(rid(c, "rt", "id"), PendingIntent.getBroadcast(c, 80, tick, flags()));
                row.setOnClickPendingIntent(rid(c, "ro", "id"), action(c, "item", e.optString("id"), e.optString("d")));
            }
            v.addView(box, row);
        }
        if (rows.isEmpty() && (!large || prayers.isEmpty())) {
            Bitmap rb = canvas(rw, 30);
            text("برای دریافت برنامه، فلنر را باز کنید", rw / 2, 20, 12, mu, false, Paint.Align.CENTER, rw);
            RemoteViews row = new RemoteViews(pkg, rid(c, "flanner_wg_row", "layout"));
            row.setImageViewBitmap(rid(c, "ri", "id"), rb);
            v.addView(box, row);
        }

        /* دکمه‌ها */
        Bitmap bb = canvas(w, 50);
        String[] labels = {"+ کار", "+ یادداشت", "تمرکز"}, acts = {"task", "note", "focus"};
        float bw = (w - 20) / 3f;
        for (int i = 0; i < 3; i++) {
            float r = w - 10 - i * bw;
            button(new RectF(r - bw + 4, 5, r - 4, 41), labels[i], i == 0, glass, night, p, ac, onac, cd, tx);
            v.setOnClickPendingIntent(rid(c, "b_" + acts[i], "id"), action(c, acts[i], "", ""));
        }
        v.setImageViewBitmap(rid(c, "barimg", "id"), bb);
        Intent open = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (open != null) v.setOnClickPendingIntent(rid(c, "root", "id"), PendingIntent.getActivity(c, 70, open, flags()));
        m.updateAppWidget(id, v);
    }

    private static PendingIntent action(Context c, String a, String id, String d) {
        Intent x = new Intent(c, WidgetActionActivity.class).putExtra("a", a).putExtra("id", id).putExtra("d", d);
        x.setData(android.net.Uri.parse("flanner://do/" + a + "/" + id + "/" + d));
        x.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 71, x, flags());
    }
}
