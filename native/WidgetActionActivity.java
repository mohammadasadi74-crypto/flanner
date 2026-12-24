package ir.flicker.flanner;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** بی‌نمایش: عمل دکمهٔ ویجت را ثبت و برنامه را باز می‌کند. */
public class WidgetActionActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FlannerWidget.sp(this).edit().putString("act", getIntent().getStringExtra("a"))
                .putString("id", getIntent().getStringExtra("id")).putString("d", getIntent().getStringExtra("d")).apply();
        Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (i != null) startActivity(i);
        finish();
    }
}
