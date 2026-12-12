package ir.flicker.flanner;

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#10181D"));
        root.setPadding(48, 48, 48, 48);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView ic = new TextView(this);
        ic.setText("\u23f0");
        ic.setTextSize(64);
        ic.setGravity(Gravity.CENTER);
        root.addView(ic);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(30);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 16, 0, 8);
        root.addView(t);

        TextView x = new TextView(this);
        x.setText(text);
        x.setTextColor(Color.parseColor("#94A6AE"));
        x.setTextSize(18);
        x.setGravity(Gravity.CENTER);
        x.setPadding(0, 0, 0, 48);
        root.addView(x);

        Button stop = new Button(this);
        stop.setText("\u062e\u0627\u0645\u0648\u0634 \u06a9\u0631\u062f\u0646");
        stop.setTextSize(22);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { send("STOP", title, text); finish(); }
        });
        root.addView(stop, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 180));

        Button snz = new Button(this);
        snz.setText("\u06f1\u06f0 \u062f\u0642\u06cc\u0642\u0647 \u062f\u06cc\u06af\u0631");
        snz.setTextSize(18);
        snz.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { send("SNOOZE", title, text); finish(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 140);
        lp.topMargin = 24;
        root.addView(snz, lp);

        Button open = new Button(this);
        open.setText("\u0628\u0627\u0632 \u06a9\u0631\u062f\u0646 \u0628\u0631\u0646\u0627\u0645\u0647");
        open.setTextSize(16);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                send("STOP", title, text);
                Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (i != null) startActivity(i);
                finish();
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 120);
        lp2.topMargin = 24;
        root.addView(open, lp2);

        setContentView(root);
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
        super.onDestroy();
    }
}
