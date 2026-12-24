package ir.flicker.flanner;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** سرویس پیش‌زمینه‌ی بیدارباش: صدای بلند و تکرارشونده + لرزش + اعلان تمام‌صفحه تا کاربر خاموش کند. */
public class WakeService extends Service {
    static final String CH = "flanner_wake_alarm";
    static final int NID = 7731;

    private MediaPlayer mp;
    private Vibrator vib;
    private PowerManager.WakeLock wl;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String title = "";
    private String text = "";

    @Override
    public IBinder onBind(Intent i) { return null; }

    private static String nz(String s) { return s == null ? "" : s; }

    private int pf() {
        int fl = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
        return fl;
    }

    private PendingIntent svc(String action) {
        Intent i = new Intent(this, WakeService.class);
        i.setAction(action);
        i.putExtra("title", title);
        i.putExtra("text", text);
        return PendingIntent.getService(this, action.hashCode(), i, pf());
    }

    private int icon() {
        int r = getResources().getIdentifier("ic_stat_flanner", "drawable", getPackageName());
        return r != 0 ? r : android.R.drawable.ic_lock_idle_alarm;
    }

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        String a = in == null ? null : in.getAction();
        if (in != null) {
            String t = in.getStringExtra("title");
            String x = in.getStringExtra("text");
            if (t != null) title = t;
            if (x != null) text = x;
        }
        if ("STOP".equals(a)) { quit(); return START_NOT_STICKY; }
        if ("SNOOZE".equals(a)) {
            WakeStore.snooze(this, title, text, mins());
            quit();
            return START_NOT_STICKY;
        }
        startFg();
        play();
        watchPower();
        h.removeCallbacksAndMessages(null);
        h.postDelayed(new Runnable() { public void run() { quit(); } }, 10 * 60 * 1000L);
        return START_NOT_STICKY;
    }

    private void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "\u0647\u0634\u062f\u0627\u0631 \u0628\u06cc\u062f\u0627\u0631\u0628\u0627\u0634", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, WakeActivity.class);
        open.putExtra("title", title);
        open.putExtra("text", text);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent full = PendingIntent.getActivity(this, 1, open, pf());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(icon())
                .setContentTitle(title.length() == 0 ? "\u0628\u06cc\u062f\u0627\u0631\u0628\u0627\u0634" : title)
                .setContentText(text)
                .setOngoing(true)
                .setAutoCancel(false)
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .addAction(0, "\u062e\u0627\u0645\u0648\u0634", svc("STOP"))
                .addAction(0, WakeLogic.fa(String.valueOf(mins())) + " دقیقه دیگر", svc("SNOOZE"));
        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NID, n);
        } catch (Exception e) { /* continue: sound may still play for a while */ }
    }

    private AudioAttributes alarmAttrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    private void play() {
        stopPlay();
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            try {
                int mx = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                int want = (int) (mx * 0.8);
                if (am.getStreamVolume(AudioManager.STREAM_ALARM) < want) am.setStreamVolume(AudioManager.STREAM_ALARM, want, 0);
            } catch (Exception e) { /* ignore */ }
            String u = WakeStore.sp(this).getString("snd", "");
            Uri uri = (u == null || u.length() == 0) ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) : Uri.parse(u);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            mp = new MediaPlayer();
            mp.setAudioAttributes(alarmAttrs());
            try {
                mp.setDataSource(this, uri);
            } catch (Exception e) {
                mp.reset();
                mp.setAudioAttributes(alarmAttrs());
                mp.setDataSource(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            }
            mp.setLooping(true);
            mp.prepare();
            mp.start();
        } catch (Exception e) { /* ignore */ }
        try {
            vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            long[] p = new long[]{0, 700, 400, 700, 400, 700, 1200};
            if (vib != null) {
                if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createWaveform(p, 0));
                else vib.vibrate(p, 0);
            }
        } catch (Exception e) { /* ignore */ }
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flanner:wake");
            wl.acquire(10 * 60 * 1000L);
        } catch (Exception e) { /* ignore */ }
    }

    private void stopPlay() {
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception e) { /* ignore */ }
        mp = null;
        try { if (vib != null) vib.cancel(); } catch (Exception e) { /* ignore */ }
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception e) { /* ignore */ }
        wl = null;
    }

    private android.content.BroadcastReceiver off;
    private long began;

    private int mins() { return WakeStore.snoozeMin(this); }

    private void watchPower() {
        began = android.os.SystemClock.elapsedRealtime();
        if (off != null) return;
        off = new android.content.BroadcastReceiver() {
            public void onReceive(Context c, Intent i) {
                long since = android.os.SystemClock.elapsedRealtime() - began;
                if (!WakeLogic.powerSnooze(WakeStore.optPwr(c), since + began, began, WakeActivity.vis, WakeActivity.visEnd) || !WakeStore.keyOk()) return;
                WakeStore.snooze(c, title, text, mins());
                quit();
            }
        };
        registerReceiver(off, new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    private void unwatch() {
        try { if (off != null) unregisterReceiver(off); } catch (Exception e) { /* ignore */ }
        off = null;
    }

    private void quit() {
        unwatch();
        h.removeCallbacksAndMessages(null);
        stopPlay();
        try { if (WakeActivity.cur != null) WakeActivity.cur.finish(); } catch (Exception e) { /* ignore */ }
        try { stopForeground(true); } catch (Exception e) { /* ignore */ }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        unwatch();
        stopPlay();
        super.onDestroy();
    }
}
