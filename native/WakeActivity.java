package ir.flicker.flanner;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/** صفحهٔ تمام‌صفحهٔ بیدارباش (نسخهٔ ۲): فونت وزیرمتن، پس‌زمینهٔ شیشه‌ای-نورانی، کشیدن به بالا = خاموش، دکمهٔ «تعویق»، دکمه‌های صدا. */
public class WakeActivity extends Activity {
    static Activity cur;
    static volatile boolean vis = false;
    static volatile long visEnd = 0;

    private static final int TEAL = 0xFF3CC0C2;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String title = "";
    private String text = "";
    private Typeface reg, bold;
    private TextView clock;
    private View content;
    private Chevrons chev;
    private boolean sent = false;

    private static String nz(String s) { return s == null ? "" : s; }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private Typeface face(String f, int style) {
        try {
            return Typeface.createFromAsset(getAssets(), "fonts/" + f);
        } catch (Exception e) {
            return Typeface.create(Typeface.DEFAULT, style);
        }
    }

    private TextView tv(String s, float sp, int color, boolean b) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(b ? bold : reg);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return t;
    }

    private GradientDrawable glass(int fill, int stroke, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(r));
        g.setStroke(dp(1), stroke);
        return g;
    }

    /** پس‌زمینه: گرادیان تیره + دو هالهٔ نورانی (فیروزه‌ای بالا-راست، بنفش پایین-چپ). */
    private static class Bg extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bg(Context c) { super(c); }
        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), hh = getHeight();
            p.setShader(new LinearGradient(0, 0, 0, hh, 0xFF0D171C, 0xFF16222B, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(new RadialGradient(w * 0.85f, hh * 0.12f, w * 0.9f, 0x553CC0C2, 0x003CC0C2, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(new RadialGradient(w * 0.1f, hh * 0.88f, w * 0.95f, 0x557C5CFF, 0x007C5CFF, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(null);
        }
    }

    /** سه فلش رو به بالا که پشت‌سرهم کم‌وزیاد می‌شوند. */
    private static class Chevrons extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float t = 0;
        private ValueAnimator an;
        Chevrons(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(Color.WHITE);
        }
        void start() {
            if (an != null) return;
            an = ValueAnimator.ofFloat(0f, 1f);
            an.setDuration(1400);
            an.setRepeatCount(ValueAnimator.INFINITE);
            an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { t = (Float) a.getAnimatedValue(); invalidate(); }
            });
            an.start();
        }
        void stop() { if (an != null) { an.cancel(); an = null; } }
        @Override
        protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight();
            float u = w / 2f;
            p.setStrokeWidth(w * 0.09f);
            for (int i = 0; i < 3; i++) {
                float ph = (t * 3f - (2 - i)) ;
                float a = (float) Math.max(0.18, 1.0 - Math.abs(((t + i * 0.22f) % 1f) - 0.35f) * 2.2f);
                p.setAlpha((int) (255 * Math.min(1f, a)));
                float y = hh * (0.28f + 0.3f * i);
                path.reset();
                path.moveTo(w / 2f - u * 0.62f, y + u * 0.30f);
                path.lineTo(w / 2f, y - u * 0.10f);
                path.lineTo(w / 2f + u * 0.62f, y + u * 0.30f);
                c.drawPath(path, p);
            }
        }
    }

    /** ظرفی که کشیدن عمودی را رهگیری می‌کند (دکمه‌ها همچنان کلیک می‌گیرند). */
    private class Swipe extends FrameLayout {
        private float downY, lastDy;
        private boolean drag;
        private VelocityTracker vt;
        private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        Swipe(Context c) { super(c); }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = e.getRawY(); drag = false; reset(); vt = VelocityTracker.obtain(); vt.addMovement(e);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (vt != null) vt.addMovement(e);
                    if (!drag && downY - e.getRawY() > slop) { drag = true; return true; }
                    break;
                default: break;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (vt != null) vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downY = e.getRawY(); return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = Math.min(0f, e.getRawY() - downY);
                    lastDy = dy;
                    float hh = Math.max(1f, getHeight());
                    content.setTranslationY(dy);
                    content.setAlpha(Math.max(0.15f, 1f - (-dy / hh) * 1.3f));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float vy = 0;
                    if (vt != null) { vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); vt.recycle(); vt = null; }
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && WakeLogic.dismiss(lastDy, getHeight(), vy)) {
                        content.animate().translationY(-getHeight()).alpha(0f).setDuration(180)
                                .setListener(new AnimatorListenerAdapter() {
                                    public void onAnimationEnd(Animator a) { act("STOP"); }
                                }).start();
                    } else {
                        content.animate().translationY(0).alpha(1f).setDuration(220)
                                .setInterpolator(new DecelerateInterpolator()).setListener(null).start();
                    }
                    drag = false;
                    return true;
                }
                default: return true;
            }
        }

        private void reset() { lastDy = 0; if (vt != null) { vt.recycle(); vt = null; } }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        cur = this;
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        immersive();
        title = nz(getIntent().getStringExtra("title"));
        text = nz(getIntent().getStringExtra("text"));
        reg = face("vazirmatn-regular.ttf", Typeface.NORMAL);
        bold = face("vazirmatn-bold.ttf", Typeface.BOLD);

        Swipe root = new Swipe(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(new Bg(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(28), dp(56), dp(28), dp(40));
        content = col;

        TextView badge = tv("\u0628\u06cc\u062f\u0627\u0631\u0628\u0627\u0634", 14, 0xFFE6EEF1, true);
        badge.setPadding(dp(18), dp(8), dp(18), dp(8));
        badge.setBackground(glass(0x26FFFFFF, 0x40FFFFFF, 22));
        col.addView(badge, new LinearLayout.LayoutParams(-2, -2));

        clock = tv("", 88, Color.WHITE, true);
        clock.setShadowLayer(dp(18), 0, 0, 0x883CC0C2);
        LinearLayout.LayoutParams lc = new LinearLayout.LayoutParams(-2, -2);
        lc.topMargin = dp(36);
        col.addView(clock, lc);

        TextView t = tv(title.length() == 0 ? "\u0628\u06cc\u062f\u0627\u0631\u0628\u0627\u0634" : title, 26, Color.WHITE, true);
        t.setMaxLines(3);
        t.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(-1, -2);
        lt.topMargin = dp(20);
        col.addView(t, lt);

        if (text.length() > 0) {
            TextView x = tv(text, 16, 0xFFA9BCC4, false);
            x.setMaxLines(4);
            x.setLineSpacing(0, 1.3f);
            LinearLayout.LayoutParams lx = new LinearLayout.LayoutParams(-1, -2);
            lx.topMargin = dp(10);
            col.addView(x, lx);
        }

        View sp = new View(this);
        col.addView(sp, new LinearLayout.LayoutParams(1, 0, 1f));

        int min = WakeStore.snoozeMin(this);
        TextView snz = tv(WakeLogic.fa(String.valueOf(min)) + " \u062f\u0642\u06cc\u0642\u0647 \u062f\u06cc\u06af\u0631", 18, Color.WHITE, true);
        snz.setBackground(glass(0x2EFFFFFF, 0x55FFFFFF, 32));
        snz.setClickable(true);
        snz.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act("SNOOZE"); }
        });
        col.addView(snz, new LinearLayout.LayoutParams(-1, dp(64)));

        chev = new Chevrons(this);
        LinearLayout.LayoutParams lcv = new LinearLayout.LayoutParams(dp(44), dp(78));
        lcv.topMargin = dp(28);
        col.addView(chev, lcv);

        TextView hint = tv("\u0628\u0631\u0627\u06cc \u062e\u0627\u0645\u0648\u0634 \u06a9\u0631\u062f\u0646\u060c \u0628\u0647 \u0628\u0627\u0644\u0627 \u0628\u06a9\u0634", 15, 0xFFC9D7DC, false);
        col.addView(hint, new LinearLayout.LayoutParams(-2, -2));

        TextView open = tv("\u0628\u0627\u0632 \u06a9\u0631\u062f\u0646 \u0628\u0631\u0646\u0627\u0645\u0647", 14, TEAL, true);
        open.setPadding(dp(16), dp(14), dp(16), dp(4));
        open.setClickable(true);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                act("STOP");
                Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (i != null) startActivity(i);
            }
        });
        col.addView(open, new LinearLayout.LayoutParams(-2, -2));

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        tick();
    }

    private void immersive() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Exception e) { /* ignore */ }
    }

    private void tick() {
        Calendar c = Calendar.getInstance();
        clock.setText(WakeLogic.clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
        h.postDelayed(new Runnable() { public void run() { tick(); } }, 1000);
    }

    /** STOP | SNOOZE را به سرویس می‌فرستد و صفحه را می‌بندد (یک‌بار). */
    private void act(String action) {
        if (sent) return;
        sent = true;
        try {
            Intent i = new Intent(this, WakeService.class);
            i.setAction(action);
            i.putExtra("title", title);
            i.putExtra("text", text);
            startService(i);
        } catch (Exception e) { /* ignore */ }
        finish();
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent ev) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            String a = WakeLogic.keyAct(WakeStore.optVol(this));
            if (a.length() > 0) {
                if (WakeStore.keyOk()) act("stop".equals(a) ? "STOP" : "SNOOZE");
                return true;
            }
        }
        return super.onKeyDown(code, ev);
    }

    @Override
    public void onBackPressed() { /* برای جلوگیری از خاموش‌کردن اتفاقی: بی‌اثر */ }

    @Override
    protected void onResume() {
        super.onResume();
        vis = true;
        immersive();
        if (chev != null) chev.start();
    }

    @Override
    protected void onPause() {
        vis = false;
        visEnd = SystemClock.elapsedRealtime();
        if (chev != null) chev.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (cur == this) cur = null;
        super.onDestroy();
    }
}
