package ir.flicker.flanner;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** صفحهٔ تمام‌صفحهٔ بیدارباش روی قفل صفحه. */
public class WakeActivity extends Activity {
    static Activity cur;

    private static String nz(String s) { return s == null ? "" : s; }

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
        final String title = nz(getIntent().getStringExtra("title"));
        final String text = nz(getIntent().getStringExtra("text"));

        final Typeface bold = font("Bold"), reg = font("Regular");
        born = android.os.SystemClock.elapsedRealtime();
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(28), dp(64), dp(28), dp(32));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#241E46"), Color.parseColor("#10181D"), Color.parseColor("#0C3A40")});
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(dp(260));
        glow.setGradientCenter(0.5f, 0.28f);
        glow.setColors(new int[]{0x555AD3D5, 0x005AD3D5});
        getWindow().getDecorView().setBackground(base);
        root.setBackground(glow);

        clock = label("", 76, Color.WHITE, bold);
        root.addView(clock);
        tick.run();
        root.addView(label(title, 26, Color.WHITE, bold));
        root.addView(label(text, 17, 0xFFB8C9CF, reg));
        root.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        int m = WakeStore.sp(this).getInt("snzMin", 10);
        TextView snz = pill("تعویق " + WakeLogic.fa(String.valueOf(m)) + " دقیقه", bold, 0x33FFFFFF);
        snz.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { send("SNOOZE", title, text); finish(); }
        });
        root.addView(snz, wide());
        TextView open = pill("باز کردن برنامه", reg, 0x14FFFFFF);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                send("STOP", title, text);
                Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (i != null) startActivity(i);
                finish();
            }
        });
        root.addView(open, wide());
        TextView hint = label("︿\nبرای خاموش کردن، بالا بکشید", 16, 0xFF5AD3D5, bold);
        hint.setPadding(0, dp(28), 0, 0);
        root.addView(hint);

        root.setOnTouchListener(new View.OnTouchListener() {
            float y0; long t0;
            public boolean onTouch(View v, MotionEvent e) {
                float dy = Math.min(0, e.getRawY() - y0);
                if (e.getAction() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); t0 = e.getEventTime(); }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) v.setTranslationY(dy);
                else {
                    float speed = -dy * 1000f / Math.max(1, e.getEventTime() - t0);
                    if (e.getAction() == MotionEvent.ACTION_UP && WakeLogic.dismiss(dy, v.getHeight(), speed)) {
                        send("STOP", title, text);
                        finish();
                    } else v.animate().translationY(0).setDuration(180).start();
                }
                return true;
            }
        });
        setContentView(root);
    }

    private long born;
    private TextView clock;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        public void run() {
            clock.setText(WakeLogic.fa(new SimpleDateFormat("HH:mm", Locale.US).format(new Date())));
            h.postDelayed(this, 1000);
        }
    };

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if ((k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)
                && WakeStore.sp(this).getBoolean("volSnz", true)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0
                    && android.os.SystemClock.elapsedRealtime() - born > 800) {
                send("SNOOZE", nz(getIntent().getStringExtra("title")), nz(getIntent().getStringExtra("text")));
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private Typeface font(String w) {
        try { return Typeface.createFromAsset(getAssets(), "fonts/Vazirmatn-" + w + ".ttf"); }
        catch (Exception e) { return Typeface.DEFAULT; }
    }

    private TextView label(String s, int sp, int color, Typeface f) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(f);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private TextView pill(String s, Typeface f, int fill) {
        TextView v = label(s, 18, Color.WHITE, f);
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(30));
        d.setStroke(dp(1), 0x40FFFFFF);
        v.setBackground(d);
        return v;
    }

    private LinearLayout.LayoutParams wide() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        p.topMargin = dp(12);
        return p;
    }

    private void send(String action, String title, String text) {
        try {
            Intent i = new Intent(this, WakeService.class);
            i.setAction(action);
            i.putExtra("title", title);
            i.putExtra("text", text);
            startService(i);
        } catch (Exception e) { /* ignore */ }
    }

    @Override
    protected void onDestroy() {
        if (cur == this) cur = null;
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
