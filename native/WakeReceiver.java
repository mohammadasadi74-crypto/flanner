package ir.flicker.flanner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class WakeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        Intent s = new Intent(c, WakeService.class);
        s.setAction("START");
        s.putExtra("title", in.getStringExtra("title"));
        s.putExtra("text", in.getStringExtra("text"));
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
            else c.startService(s);
        } catch (Exception e) { /* ignore */ }
    }
}
