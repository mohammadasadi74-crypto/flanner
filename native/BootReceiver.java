package ir.flicker.flanner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        try { WakeStore.reschedule(c); } catch (Exception e) { /* ignore */ }
    }
}
