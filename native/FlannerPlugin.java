package ir.flicker.flanner;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Base64;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

@CapacitorPlugin(name = "Flanner")
public class FlannerPlugin extends Plugin {

    private static Ringtone curTone;

    private Context ctx() { return getContext(); }

    @PluginMethod
    public void openUrl(PluginCall call) {
        String u = call.getString("url");
        if (u == null) { call.reject("no url"); return; }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void openApp(PluginCall call) {
        String p = call.getString("pkg");
        Intent i = p == null ? null : ctx().getPackageManager().getLaunchIntentForPackage(p);
        if (i == null) { call.reject("not found"); return; }
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void listApps(PluginCall call) {
        final PackageManager pm = ctx().getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN, null);
        q.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> l = pm.queryIntentActivities(q, 0);
        Collections.sort(l, (x, y) -> x.loadLabel(pm).toString().compareToIgnoreCase(y.loadLabel(pm).toString()));
        JSArray a = new JSArray();
        for (ResolveInfo r : l) {
            if (r.activityInfo.packageName.equals(ctx().getPackageName())) continue;
            JSObject o = new JSObject();
            o.put("pkg", r.activityInfo.packageName);
            o.put("label", r.loadLabel(pm).toString());
            a.put(o);
        }
        JSObject res = new JSObject();
        res.put("apps", a);
        call.resolve(res);
    }

    @PluginMethod
    public void pickFile(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(call, i, "pickDone");
    }

    @ActivityCallback
    private void pickDone(PluginCall call, ActivityResult r) {
        if (call == null) return;
        if (r.getResultCode() != Activity.RESULT_OK || r.getData() == null || r.getData().getData() == null) {
            call.reject("cancel");
            return;
        }
        Uri u = r.getData().getData();
        try {
            ctx().getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception e) { /* ignore */ }
        String name = "file";
        Cursor cu = ctx().getContentResolver().query(u, null, null, null, null);
        try {
            if (cu != null && cu.moveToFirst()) {
                int ix = cu.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (ix >= 0) name = cu.getString(ix);
            }
        } finally { if (cu != null) cu.close(); }
        String m = ctx().getContentResolver().getType(u);
        JSObject o = new JSObject();
        o.put("uri", u.toString());
        o.put("name", name);
        o.put("mime", m == null ? "*/*" : m);
        call.resolve(o);
    }

    @PluginMethod
    public void openFile(PluginCall call) {
        try {
            Uri u = Uri.parse(call.getString("uri"));
            String m = call.getString("mime", "*/*");
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, m);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void openData(PluginCall call) {
        try {
            String b = call.getString("base64");
            if (b == null) { call.reject("no data"); return; }
            String name = call.getString("name", "file");
            String mime = call.getString("mime", "*/*");
            java.io.File dir = new java.io.File(ctx().getCacheDir(), "att");
            if (!dir.exists()) dir.mkdirs();
            String safe = name.replaceAll("[^\\p{L}\\p{N}._-]", "_");
            if (safe.length() == 0) safe = "file";
            java.io.File f = new java.io.File(dir, safe);
            java.io.FileOutputStream os = new java.io.FileOutputStream(f);
            try { os.write(Base64.decode(b, Base64.DEFAULT)); } finally { os.close(); }
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx(), ctx().getPackageName() + ".fileprovider", f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    private boolean fsiOk() {
        if (Build.VERSION.SDK_INT < 34) return true;
        try {
            NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
            return (Boolean) NotificationManager.class.getMethod("canUseFullScreenIntent").invoke(nm);
        } catch (Exception e) { return true; }
    }

    private static boolean miui() {
        return Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT).matches(".*(xiaomi|redmi|poco).*");
    }

    @PluginMethod
    public void lockStatus(PluginCall call) {
        JSObject r = new JSObject();
        r.put("fsi", fsiOk());
        r.put("miui", miui());
        call.resolve(r);
    }

    /** صفحهٔ دسترسی «نمایش روی صفحهٔ قفل»؛ اگر باز نشد، صفحهٔ اطلاعات برنامه. */
    @PluginMethod
    public void openLockPerm(PluginCall call) {
        String pkg = getContext().getPackageName();
        Uri u = Uri.parse("package:" + pkg);
        java.util.List<Intent> l = new java.util.ArrayList<>();
        if (!fsiOk()) l.add(new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", u));
        if (miui()) {
            Intent m = new Intent("miui.intent.action.APP_PERM_EDITOR");
            m.setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity");
            m.putExtra("extra_pkgname", pkg);
            l.add(m);
        }
        l.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u));
        for (Intent i : l) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);
                call.resolve();
                return;
            } catch (Exception e) { /* بعدی */ }
        }
        call.reject("fail");
    }

    @PluginMethod
    public void setWidget(PluginCall call) {
        FlannerWidget.sp(getContext()).edit().putString("data", call.getString("data", "{}")).apply();
        try { FlannerWidget.refresh(getContext()); } catch (Exception e) { /* ignore */ }
        call.resolve();
    }

    @PluginMethod
    public void takeWidgetAction(PluginCall call) {
        SharedPreferences s = FlannerWidget.sp(getContext());
        JSObject r = new JSObject();
        r.put("a", s.getString("act", ""));
        r.put("id", s.getString("id", ""));
        r.put("d", s.getString("d", ""));
        s.edit().remove("act").apply();
        call.resolve(r);
    }

    @PluginMethod
    public void getTicks(PluginCall call) {
        JSObject r = new JSObject();
        r.put("list", FlannerWidget.queue(getContext()).toString());
        call.resolve(r);
    }

    /** تنها تیک‌هایی که برنامه ذخیره کرده از صف برداشته می‌شوند. */
    @PluginMethod
    public void clearTicks(PluginCall call) {
        try {
            long upto = Long.parseLong(call.getString("upto", "0"));
            org.json.JSONArray q = FlannerWidget.queue(getContext()), out = new org.json.JSONArray();
            for (int i = 0; i < q.length(); i++)
                if (q.getJSONObject(i).optLong("at") > upto) out.put(q.getJSONObject(i));
            FlannerWidget.sp(getContext()).edit().putString("q", out.toString()).apply();
            FlannerWidget.refresh(getContext());
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    /* ---- پیوست بدون کپی: انتخاب با مجوز ماندگار ---- */
    @PluginMethod
    public void pickFiles(PluginCall call) {
        String[] types = call.getString("accept", "*/*").split(",");
        for (int k = 0; k < types.length; k++) if (!types[k].contains("/")) { types = new String[]{"*/*"}; break; }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(types.length == 1 ? types[0] : "*/*");
        if (types.length > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, types);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, Boolean.TRUE.equals(call.getBoolean("multi", false)));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(call, i, "filesDone");
    }

    @ActivityCallback
    private void filesDone(PluginCall call, ActivityResult result) {
        if (call == null) return;
        org.json.JSONArray out = new org.json.JSONArray();
        Intent d = result.getData();
        if (result.getResultCode() == android.app.Activity.RESULT_OK && d != null) {
            java.util.List<Uri> uris = new java.util.ArrayList<>();
            if (d.getClipData() != null)
                for (int k = 0; k < d.getClipData().getItemCount(); k++) uris.add(d.getClipData().getItemAt(k).getUri());
            else if (d.getData() != null) uris.add(d.getData());
            for (Uri u : uris) {
                try { out.put(describe(u)); } catch (Exception e) { /* فایل ناخوانا */ }
            }
        }
        JSObject r = new JSObject();
        r.put("files", out);
        call.resolve(r);
    }

    private org.json.JSONObject describe(Uri u) throws org.json.JSONException {
        android.content.ContentResolver cr = getContext().getContentResolver();
        boolean persisted = true;
        try {
            cr.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            SharedPreferences p = attPrefs();
            java.util.Set<String> mine = new java.util.HashSet<>(p.getStringSet("uris", new java.util.HashSet<String>()));
            mine.add(u.toString());
            p.edit().putStringSet("uris", mine).apply();
        } catch (Exception e) { persisted = false; }
        String name = "file";
        long size = 0;
        Cursor c = cr.query(u, null, null, null, null);
        if (c != null) {
            try {
                if (c.moveToFirst()) {
                    int n = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    int z = c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                    if (n >= 0) name = c.getString(n);
                    if (z >= 0) size = c.getLong(z);
                }
            } finally { c.close(); }
        }
        String type = cr.getType(u);
        return new org.json.JSONObject().put("uri", u.toString()).put("name", name)
                .put("size", size).put("type", type == null ? "" : type).put("persisted", persisted);
    }

    private SharedPreferences attPrefs() { return getContext().getSharedPreferences("flanner_att", Context.MODE_PRIVATE); }

    /** مجوز پیوست‌هایی که دیگر استفاده نمی‌شوند آزاد می‌شود (فقط آن‌هایی که خود پیوست گرفته). */
    @PluginMethod
    public void keepFiles(PluginCall call) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(call.getString("uris", "[]"));
            java.util.Set<String> keep = new java.util.HashSet<>();
            for (int k = 0; k < a.length(); k++) keep.add(a.getString(k));
            java.util.Set<String> mine = new java.util.HashSet<>(attPrefs().getStringSet("uris", new java.util.HashSet<String>()));
            for (String u : new java.util.ArrayList<>(mine)) {
                if (keep.contains(u)) continue;
                try {
                    getContext().getContentResolver().releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception e) { /* از قبل آزاد */ }
                mine.remove(u);
            }
            attPrefs().edit().putStringSet("uris", mine).apply();
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    /** صدای دلخواه کاربر در پوشهٔ Notifications/Flanner تا سیستم هنگام اعلان آن را بخواند. */
    @PluginMethod
    public void saveTone(PluginCall call) {
        if (Build.VERSION.SDK_INT < 29) { call.reject("old"); return; }
        try {
            byte[] data = android.util.Base64.decode(call.getString("data", ""), android.util.Base64.DEFAULT);
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, call.getString("name", "tone.mp3"));
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, call.getString("mime", "audio/mpeg"));
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Notifications/Flanner");
            v.put("is_notification", 1);
            android.content.ContentResolver cr = getContext().getContentResolver();
            Uri u = cr.insert(android.provider.MediaStore.Audio.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
            java.io.OutputStream o = cr.openOutputStream(u);
            try { o.write(data); } finally { o.close(); }
            JSObject r = new JSObject();
            r.put("uri", u.toString());
            call.resolve(r);
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void hasTone(PluginCall call) {
        boolean ok = false;
        try {
            java.io.InputStream in = getContext().getContentResolver().openInputStream(Uri.parse(call.getString("uri", "")));
            if (in != null) { ok = true; in.close(); }
        } catch (Exception e) { /* نیست */ }
        JSObject r = new JSObject();
        r.put("ok", ok);
        call.resolve(r);
    }

    @PluginMethod
    public void setWakes(PluginCall call) {
        try {
            JSArray l = call.getArray("list");
            WakeStore.sp(ctx()).edit()
                    .putString("list", l == null ? "[]" : l.toString())
                    .putString("snd", call.getString("snd", ""))
                    .apply();
            WakeStore.reschedule(ctx());
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void setWakeOpts(PluginCall call) {
        try {
            Integer m = call.getInt("min", 10);
            WakeStore.sp(ctx()).edit()
                    .putString("vol", call.getString("vol", "snooze"))
                    .putString("pwr", call.getString("pwr", "snooze"))
                    .putInt("min", WakeLogic.clampMin(m == null ? 10 : m))
                    .apply();
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void stopWake(PluginCall call) {
        try {
            Intent i = new Intent(ctx(), WakeService.class);
            i.setAction("STOP");
            ctx().startService(i);
        } catch (Exception e) { /* ignore */ }
        call.resolve();
    }

    @PluginMethod
    public void snoozeWake(PluginCall call) {
        try {
            Integer m = call.getInt("min", 10);
            WakeStore.snooze(ctx(), call.getString("title", ""), call.getString("text", ""), m == null ? 10 : m);
        } catch (Exception e) { /* ignore */ }
        call.resolve();
    }

    private OutputStream wos;
    private java.io.File cacheF;

    private void closeW() {
        try { if (wos != null) wos.close(); } catch (Exception e) { /* ignore */ }
        wos = null;
    }

    @PluginMethod
    public void beginWrite(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(call.getString("mime", "application/octet-stream"));
        i.putExtra(Intent.EXTRA_TITLE, call.getString("name", "flanner.bin"));
        startActivityForResult(call, i, "beginDone");
    }

    @ActivityCallback
    private void beginDone(PluginCall call, ActivityResult r) {
        if (call == null) return;
        if (r.getResultCode() != Activity.RESULT_OK || r.getData() == null || r.getData().getData() == null) {
            call.reject("cancel");
            return;
        }
        try {
            closeW();
            wos = ctx().getContentResolver().openOutputStream(r.getData().getData(), "wt");
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void writeChunk(PluginCall call) {
        try {
            if (wos == null) { call.reject("no stream"); return; }
            String b = call.getString("base64", "");
            wos.write(Base64.decode(b, Base64.DEFAULT));
            call.resolve();
        } catch (Exception e) { closeW(); call.reject("fail"); }
    }

    @PluginMethod
    public void endWrite(PluginCall call) {
        closeW();
        call.resolve();
    }

    @PluginMethod
    public void beginCache(PluginCall call) {
        try {
            closeW();
            java.io.File dir = new java.io.File(ctx().getCacheDir(), "att");
            if (!dir.exists()) dir.mkdirs();
            java.io.File[] old = dir.listFiles();
            if (old != null) for (java.io.File f : old) f.delete();
            String name = call.getString("name", "file");
            String safe = name.replaceAll("[^\\p{L}\\p{N}._-]", "_");
            if (safe.length() == 0) safe = "file";
            cacheF = new java.io.File(dir, safe);
            wos = new java.io.FileOutputStream(cacheF);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void openCached(PluginCall call) {
        try {
            closeW();
            if (cacheF == null) { call.reject("no file"); return; }
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx(), ctx().getPackageName() + ".fileprovider", cacheF);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, call.getString("mime", "*/*"));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    private Uri pendingUri;
    private java.io.InputStream ris;

    private void closeR() {
        try { if (ris != null) ris.close(); } catch (Exception e) { /* ignore */ }
        ris = null;
    }

    private Uri shareable(Uri u) {
        if ("file".equals(u.getScheme())) {
            return androidx.core.content.FileProvider.getUriForFile(ctx(), ctx().getPackageName() + ".fileprovider", new java.io.File(u.getPath()));
        }
        return u;
    }

    @PluginMethod
    public void folderBegin(PluginCall call) {
        try {
            closeW();
            String sub = call.getString("sub", "Documents/Flanner");
            String name = call.getString("name", "file");
            String mime = call.getString("mime", "application/octet-stream");
            if (Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, sub);
                v.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
                Uri coll;
                if (mime.startsWith("image/") && sub.startsWith("Pictures"))
                    coll = android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
                else if (mime.startsWith("video/") && sub.startsWith("Movies"))
                    coll = android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
                else
                    coll = android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri u = ctx().getContentResolver().insert(coll, v);
                if (u == null) { call.reject("insert failed"); return; }
                wos = ctx().getContentResolver().openOutputStream(u, "w");
                pendingUri = u;
            } else {
                java.io.File dir = new java.io.File(ctx().getExternalFilesDir(null), sub);
                if (!dir.exists()) dir.mkdirs();
                java.io.File f = new java.io.File(dir, name);
                int n = 1;
                while (f.exists()) { f = new java.io.File(dir, n + "_" + name); n++; }
                wos = new java.io.FileOutputStream(f);
                pendingUri = Uri.fromFile(f);
            }
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void folderEnd(PluginCall call) {
        closeW();
        try {
            if (pendingUri != null && Build.VERSION.SDK_INT >= 29 && "content".equals(pendingUri.getScheme())) {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
                ctx().getContentResolver().update(pendingUri, v, null, null);
            }
        } catch (Exception e) { /* ignore */ }
        JSObject r = new JSObject();
        String path = "";
        try {
            if (pendingUri != null) {
                if ("file".equals(pendingUri.getScheme())) path = pendingUri.getPath();
                else {
                    android.database.Cursor c = ctx().getContentResolver().query(pendingUri, new String[]{android.provider.MediaStore.MediaColumns.DATA}, null, null, null);
                    if (c != null) {
                        if (c.moveToFirst()) path = c.getString(0) == null ? "" : c.getString(0);
                        c.close();
                    }
                }
            }
        } catch (Exception e) { /* ignore */ }
        r.put("uri", pendingUri == null ? "" : pendingUri.toString());
        r.put("path", path);
        pendingUri = null;
        call.resolve(r);
    }

    @PluginMethod
    public void readOpen(PluginCall call) {
        try {
            closeR();
            Uri u = Uri.parse(call.getString("uri", ""));
            ris = ctx().getContentResolver().openInputStream(u);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void readChunk(PluginCall call) {
        try {
            if (ris == null) { call.reject("no stream"); return; }
            Integer ln = call.getInt("len", 786432);
            int n = ln == null ? 786432 : ln;
            byte[] b = new byte[n];
            int got = 0;
            while (got < n) {
                int r = ris.read(b, got, n - got);
                if (r < 0) break;
                got += r;
            }
            JSObject o = new JSObject();
            o.put("b64", got == 0 ? "" : Base64.encodeToString(b, 0, got, Base64.NO_WRAP));
            o.put("n", got);
            call.resolve(o);
        } catch (Exception e) { closeR(); call.reject("fail"); }
    }

    @PluginMethod
    public void readClose(PluginCall call) {
        closeR();
        call.resolve();
    }

    @PluginMethod
    public void deleteUri(PluginCall call) {
        try {
            Uri u = Uri.parse(call.getString("uri", ""));
            if ("file".equals(u.getScheme())) new java.io.File(u.getPath()).delete();
            else ctx().getContentResolver().delete(u, null, null);
        } catch (Exception e) { /* ignore */ }
        call.resolve();
    }

    @PluginMethod
    public void shareUri(PluginCall call) {
        try {
            Uri u = shareable(Uri.parse(call.getString("uri", "")));
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(call.getString("mime", "*/*"));
            send.putExtra(Intent.EXTRA_STREAM, u);
            String tx = call.getString("text");
            if (tx != null && tx.length() > 0) send.putExtra(Intent.EXTRA_TEXT, tx);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent c = Intent.createChooser(send, call.getString("title", ""));
            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(c);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void shareCached(PluginCall call) {
        try {
            closeW();
            if (cacheF == null) { call.reject("no file"); return; }
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx(), ctx().getPackageName() + ".fileprovider", cacheF);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(call.getString("mime", "*/*"));
            send.putExtra(Intent.EXTRA_STREAM, u);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent c = Intent.createChooser(send, "");
            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(c);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void shareText(PluginCall call) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, call.getString("text", ""));
            Intent c = Intent.createChooser(send, "");
            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(c);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void folderList(PluginCall call) {
        try {
            String sub = call.getString("sub", "");
            String prefix = call.getString("prefix", "");
            JSArray arr = new JSArray();
            if (Build.VERSION.SDK_INT >= 29) {
                String rp = sub.endsWith("/") ? sub : sub + "/";
                Uri coll = android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
                android.database.Cursor c = ctx().getContentResolver().query(coll,
                        new String[]{android.provider.MediaStore.MediaColumns._ID, android.provider.MediaStore.MediaColumns.DISPLAY_NAME, android.provider.MediaStore.MediaColumns.DATE_ADDED},
                        android.provider.MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + android.provider.MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
                        new String[]{rp, prefix + "%"}, android.provider.MediaStore.MediaColumns.DATE_ADDED + " DESC");
                if (c != null) {
                    while (c.moveToNext()) {
                        JSObject o = new JSObject();
                        o.put("uri", android.content.ContentUris.withAppendedId(coll, c.getLong(0)).toString());
                        o.put("name", c.getString(1));
                        o.put("t", c.getLong(2));
                        arr.put(o);
                    }
                    c.close();
                }
            } else {
                java.io.File dir = new java.io.File(ctx().getExternalFilesDir(null), sub);
                java.io.File[] fs = dir.listFiles();
                if (fs != null) for (java.io.File f : fs) {
                    if (f.getName().startsWith(prefix)) {
                        JSObject o = new JSObject();
                        o.put("uri", Uri.fromFile(f).toString());
                        o.put("name", f.getName());
                        o.put("t", f.lastModified() / 1000);
                        arr.put(o);
                    }
                }
            }
            JSObject r = new JSObject();
            r.put("list", arr);
            call.resolve(r);
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void openUri(PluginCall call) {
        try {
            Uri u = shareable(Uri.parse(call.getString("uri", "")));
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, call.getString("mime", "*/*"));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx().startActivity(i);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void pickMedia(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(call.getString("mime", "*/*"));
        Boolean mu = call.getBoolean("multiple", true);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, mu == null || mu.booleanValue());
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(call, i, "pickMediaDone");
    }

    @ActivityCallback
    private void pickMediaDone(PluginCall call, ActivityResult r) {
        if (call == null) return;
        if (r.getResultCode() != Activity.RESULT_OK || r.getData() == null) { call.reject("cancel"); return; }
        try {
            JSArray arr = new JSArray();
            Intent d = r.getData();
            java.util.ArrayList<Uri> us = new java.util.ArrayList<Uri>();
            if (d.getClipData() != null) {
                for (int k = 0; k < d.getClipData().getItemCount(); k++) us.add(d.getClipData().getItemAt(k).getUri());
            } else if (d.getData() != null) {
                us.add(d.getData());
            }
            for (Uri u : us) {
                try { ctx().getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* not persistable */ }
                JSObject o = new JSObject();
                String name = "file";
                long size = 0;
                android.database.Cursor c = ctx().getContentResolver().query(u, null, null, null, null);
                if (c != null) {
                    if (c.moveToFirst()) {
                        int ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        int si = c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                        if (ni >= 0 && c.getString(ni) != null) name = c.getString(ni);
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
                    }
                    c.close();
                }
                String mt = ctx().getContentResolver().getType(u);
                o.put("uri", u.toString());
                o.put("name", name);
                o.put("size", size);
                o.put("mime", mt == null ? "" : mt);
                arr.put(o);
            }
            JSObject res = new JSObject();
            res.put("list", arr);
            call.resolve(res);
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void mediaMeta(PluginCall call) {
        android.media.MediaMetadataRetriever m = new android.media.MediaMetadataRetriever();
        try {
            Uri u = Uri.parse(call.getString("uri", ""));
            m.setDataSource(ctx(), u);
            String w = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            String du = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            String ro = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            long dur = du == null ? 0L : Long.parseLong(du);
            int wi = w == null ? 0 : Integer.parseInt(w);
            int hi = h == null ? 0 : Integer.parseInt(h);
            if ("90".equals(ro) || "270".equals(ro)) { int t = wi; wi = hi; hi = t; }
            JSObject o = new JSObject();
            o.put("w", wi);
            o.put("h", hi);
            o.put("dur", dur / 1000.0);
            android.graphics.Bitmap bm = m.getFrameAtTime(Math.min(1000000L, dur * 100L), android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bm != null) {
                int tw = Math.min(600, bm.getWidth());
                int th = Math.max(1, bm.getHeight() * tw / Math.max(1, bm.getWidth()));
                android.graphics.Bitmap sc = android.graphics.Bitmap.createScaledBitmap(bm, tw, th, true);
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                sc.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, bo);
                o.put("th", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
            }
            call.resolve(o);
        } catch (Exception e) {
            call.resolve(new JSObject());
        } finally {
            try { m.release(); } catch (Exception e) { /* ignore */ }
        }
    }

    @PluginMethod
    public void saveFile(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(call.getString("mime", "application/octet-stream"));
        i.putExtra(Intent.EXTRA_TITLE, call.getString("name", "flanner.txt"));
        startActivityForResult(call, i, "saveDone");
    }

    @ActivityCallback
    private void saveDone(PluginCall call, ActivityResult r) {
        if (call == null) return;
        if (r.getResultCode() != Activity.RESULT_OK || r.getData() == null || r.getData().getData() == null) {
            call.reject("cancel");
            return;
        }
        Uri u = r.getData().getData();
        try (OutputStream os = ctx().getContentResolver().openOutputStream(u, "wt")) {
            String b = call.getString("base64");
            byte[] d = b != null ? Base64.decode(b, Base64.DEFAULT)
                    : call.getString("text", "").getBytes(StandardCharsets.UTF_8);
            os.write(d);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    private NotificationManager nm() {
        return (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
    }

    @PluginMethod
    public void hasDnd(PluginCall call) {
        JSObject o = new JSObject();
        o.put("granted", nm().isNotificationPolicyAccessGranted());
        call.resolve(o);
    }

    @PluginMethod
    public void requestDnd(PluginCall call) {
        Intent i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx().startActivity(i);
        call.resolve();
    }

    @PluginMethod
    public void setDnd(PluginCall call) {
        NotificationManager n = nm();
        if (!n.isNotificationPolicyAccessGranted()) { call.reject("no permission"); return; }
        SharedPreferences sp = ctx().getSharedPreferences("flanner", Context.MODE_PRIVATE);
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        if (on) {
            if (!sp.contains("prev")) sp.edit().putInt("prev", n.getCurrentInterruptionFilter()).apply();
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS);
        } else if (sp.contains("prev")) {
            n.setInterruptionFilter(sp.getInt("prev", NotificationManager.INTERRUPTION_FILTER_ALL));
            sp.edit().remove("prev").apply();
        }
        call.resolve();
    }

    @PluginMethod
    public void openNotifSettings(PluginCall call) {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx().getPackageName());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx().startActivity(i);
        call.resolve();
    }

    @PluginMethod
    public void getIcons(PluginCall call) {
        PackageManager pm = ctx().getPackageManager();
        JSArray arr = call.getArray("pkgs");
        JSObject out = new JSObject();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                try {
                    String p = arr.getString(i);
                    Drawable d = pm.getApplicationIcon(p);
                    Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(b);
                    d.setBounds(0, 0, 96, 96);
                    d.draw(c);
                    ByteArrayOutputStream os = new ByteArrayOutputStream();
                    b.compress(Bitmap.CompressFormat.PNG, 100, os);
                    out.put(p, Base64.encodeToString(os.toByteArray(), Base64.NO_WRAP));
                } catch (Exception e) { /* skip this app */ }
            }
        }
        JSObject res = new JSObject();
        res.put("icons", out);
        call.resolve(res);
    }

    @PluginMethod
    public void pickContact(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        startActivityForResult(call, i, "contactDone");
    }

    @ActivityCallback
    private void contactDone(PluginCall call, ActivityResult r) {
        if (call == null) return;
        if (r.getResultCode() != Activity.RESULT_OK || r.getData() == null || r.getData().getData() == null) {
            call.reject("cancel");
            return;
        }
        Uri u = r.getData().getData();
        Cursor c = ctx().getContentResolver().query(u, new String[]{
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME}, null, null, null);
        JSObject o = new JSObject();
        try {
            if (c != null && c.moveToFirst()) {
                o.put("number", c.getString(0));
                o.put("name", c.getString(1));
            }
        } finally { if (c != null) c.close(); }
        call.resolve(o);
    }

    @PluginMethod
    public void listSounds(PluginCall call) {
        JSArray a = new JSArray();
        try {
            RingtoneManager rm = new RingtoneManager(ctx());
            rm.setType(RingtoneManager.TYPE_ALARM | RingtoneManager.TYPE_NOTIFICATION);
            Cursor c = rm.getCursor();
            try {
                while (c.moveToNext()) {
                    JSObject o = new JSObject();
                    o.put("title", c.getString(RingtoneManager.TITLE_COLUMN_INDEX));
                    o.put("uri", rm.getRingtoneUri(c.getPosition()).toString());
                    a.put(o);
                }
            } finally { c.close(); }
        } catch (Exception e) { /* return what we have */ }
        JSObject res = new JSObject();
        res.put("sounds", a);
        call.resolve(res);
    }

    @PluginMethod
    public void playSound(PluginCall call) {
        try {
            if (curTone != null) curTone.stop();
            String u = call.getString("uri", "");
            boolean alarm = Boolean.TRUE.equals(call.getBoolean("alarm", false));
            Uri uri = (u == null || u.isEmpty())
                    ? RingtoneManager.getDefaultUri(alarm ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION)
                    : Uri.parse(u);
            curTone = RingtoneManager.getRingtone(ctx(), uri);
            if (curTone != null) curTone.play();
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }

    @PluginMethod
    public void stopSound(PluginCall call) {
        try { if (curTone != null) curTone.stop(); } catch (Exception e) { /* ignore */ }
        call.resolve();
    }

    @PluginMethod
    public void makeChannel(PluginCall call) {
        if (Build.VERSION.SDK_INT < 26) { call.resolve(); return; }
        try {
            NotificationManager n = nm();
            String id = call.getString("id");
            if (id == null || n.getNotificationChannel(id) != null) { call.resolve(); return; }
            boolean alarm = Boolean.TRUE.equals(call.getBoolean("alarm", false));
            String u = call.getString("uri", "");
            Uri uri = (u == null || u.isEmpty())
                    ? RingtoneManager.getDefaultUri(alarm ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION)
                    : Uri.parse(u);
            NotificationChannel ch = new NotificationChannel(id, call.getString("name", id), NotificationManager.IMPORTANCE_HIGH);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(alarm ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            ch.setSound(uri, aa);
            ch.enableVibration(true);
            if (alarm) ch.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 600});
            n.createNotificationChannel(ch);
            call.resolve();
        } catch (Exception e) { call.reject("fail"); }
    }
}
