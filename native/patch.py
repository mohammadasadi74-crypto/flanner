import os, shutil, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image, ImageDraw
from icon import render

A = 'android/app/src/main'
pk = A + '/java/ir/flicker/flanner'
os.makedirs(pk, exist_ok=True)
for _f in os.listdir('native'):
    if _f.endswith('.java'):
        shutil.copy('native/' + _f, pk + '/' + _f)
shutil.copytree('native/fonts', 'android/app/src/main/assets/fonts', dirs_exist_ok=True)
open(pk + '/MainActivity.java', 'w').write('''package ir.flicker.flanner;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(FlannerPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
''')

mf = A + '/AndroidManifest.xml'
t = open(mf, encoding='utf8').read()
add = ('<uses-permission android:name="android.permission.ACCESS_NOTIFICATION_POLICY"/>\n'
       '    <uses-permission android:name="android.permission.VIBRATE"/>\n'
       '    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM"/>\n'
       '    <uses-permission android:name="android.permission.USE_EXACT_ALARM"/>\n'
       '    <uses-permission android:name="android.permission.WAKE_LOCK"/>\n'
       '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>\n'
       '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/>\n'
       '    <uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT"/>\n'
       '    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>\n'
       '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>\n'
       '    <uses-permission android:name="android.permission.RECORD_AUDIO"/>\n'
       '    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS"/>\n'
       '    <uses-permission android:name="android.permission.CAMERA"/>\n'
       '    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>\n'
       '    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>\n'
       '    <uses-feature android:name="android.hardware.camera" android:required="false"/>\n'
       '    <uses-feature android:name="android.hardware.microphone" android:required="false"/>\n'
       '    <uses-feature android:name="android.hardware.location.gps" android:required="false"/>\n'
       '    <queries><intent><action android:name="android.intent.action.MAIN"/>'
       '<category android:name="android.intent.category.LAUNCHER"/></intent></queries>\n    ')
assert '<application' in t
t = t.replace('<application', add + '<application', 1)
comp = ('    <activity android:name=".WakeActivity" android:exported="false" android:launchMode="singleTask" '
        'android:showWhenLocked="true" android:turnScreenOn="true" android:excludeFromRecents="true" '
        'android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>\n'
        '    <service android:name=".WakeService" android:exported="false" android:foregroundServiceType="mediaPlayback"/>\n'
        '    <receiver android:name=".WakeReceiver" android:exported="false"/>\n'
        '    <receiver android:name=".BootReceiver" android:exported="true"><intent-filter>'
        '<action android:name="android.intent.action.BOOT_COMPLETED"/>'
        '<action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>'
        '<action android:name="android.intent.action.TIME_SET"/>'
        '<action android:name="android.intent.action.TIMEZONE_CHANGED"/></intent-filter></receiver>\n'
        '    <activity android:name=".WidgetActionActivity" android:exported="false" android:excludeFromRecents="true" android:taskAffinity="" android:theme="@android:style/Theme.NoDisplay"/>\n'
        '    <receiver android:name=".FlannerWidget" android:exported="true" android:label="فلنر متوسط"><intent-filter>'
        '<action android:name="android.appwidget.action.APPWIDGET_UPDATE"/>'
        '<action android:name="android.intent.action.TIME_SET"/>'
        '<action android:name="android.intent.action.TIMEZONE_CHANGED"/></intent-filter>'
        '<meta-data android:name="android.appwidget.provider" android:resource="@xml/flanner_wg_info"/></receiver>\n'
        '    <receiver android:name=".FlannerWidgetSmall" android:exported="true" android:label="فلنر کوچک"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter>'
        '<meta-data android:name="android.appwidget.provider" android:resource="@xml/flanner_wg_small"/></receiver>\n'
        '    <receiver android:name=".FlannerWidgetLarge" android:exported="true" android:label="فلنر بزرگ"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter>'
        '<meta-data android:name="android.appwidget.provider" android:resource="@xml/flanner_wg_large"/></receiver>\n')
assert '</application>' in t
t = t.replace('</application>', comp + '</application>', 1)
open(mf, 'w', encoding='utf8').write(t)

res = A + '/res'
shutil.copytree('native/res', res, dirs_exist_ok=True)
# مسیر فایل‌های اشتراکی برای باز کردن سند پیوست‌شده با برنامه‌ی دیگر (FileProvider)
os.makedirs(res + '/xml', exist_ok=True)
open(res + '/xml/file_paths.xml', 'w').write('<?xml version="1.0" encoding="utf-8"?>\n<paths xmlns:android="http://schemas.android.com/apk/res/android">\n    <external-path name="my_images" path="." />\n    <cache-path name="my_cache_images" path="." />\n    <external-files-path name="flanner_ext" path="." />\n</paths>\n')
os.makedirs(res + '/drawable', exist_ok=True)
open(res + '/drawable/ic_stat_flanner.xml', 'w').write('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FFFFFFFF" android:fillType="evenOdd" android:pathData="M12,2a10,10 0 1,0 0,20a10,10 0 1,0 0,-20zM12.5,7h-1.5v6l5.2,3.1 0.8,-1.2 -4.5,-2.7z"/></vector>')


def rounded(img, circle=False):
    m = Image.new('L', img.size, 0)
    r = img.size[0] // 2 if circle else int(img.size[0] * 0.22)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, img.size[0] - 1, img.size[1] - 1), radius=r, fill=255)
    o = img.copy(); o.putalpha(m); return o

# legacy (pre-Android 8) icons + adaptive layers (Android 8+, themed/monochrome on Android 13+)
for d, z in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
    os.makedirs(f'{res}/mipmap-{d}', exist_ok=True)
    full = render(z, 'full')
    rounded(full).save(f'{res}/mipmap-{d}/ic_launcher.png')
    rounded(full, True).save(f'{res}/mipmap-{d}/ic_launcher_round.png')
for d, z in [('mdpi', 108), ('hdpi', 162), ('xhdpi', 216), ('xxhdpi', 324), ('xxxhdpi', 432)]:
    render(z, 'fg').save(f'{res}/mipmap-{d}/ic_launcher_foreground.png')
    render(z, 'mono').save(f'{res}/mipmap-{d}/ic_launcher_monochrome.png')
os.makedirs(res + '/mipmap-anydpi-v26', exist_ok=True)
xml = ('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
       '  <background android:drawable="@color/ic_launcher_background"/>\n'
       '  <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
       '  <monochrome android:drawable="@mipmap/ic_launcher_monochrome"/>\n</adaptive-icon>\n')
for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
    open(f'{res}/mipmap-anydpi-v26/{n}', 'w').write(xml)
os.makedirs(res + '/values', exist_ok=True)
open(res + '/values/ic_launcher_background.xml', 'w').write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">#52628C</color>\n</resources>\n')
print('patched')

# ---------------------------------------------------------------------------
# شناسه و نسخه‌ی ثابت برنامه تا هر APK جدید «روی نسخه قبلی» نصب شود (آپدیت، نه نصب جدید)
#   1) applicationId همیشه ir.flicker.flanner است (تغییرش یعنی برنامه‌ی دیگر)
#   2) versionCode با هر ساخت بزرگ‌تر می‌شود (اندروید نصب نسخه‌ی کوچک‌تر یا مساوی را رد می‌کند)
#   3) امضا همیشه با همین debug.keystore داخل مخزن انجام می‌شود (امضای متفاوت = «برنامه نصب نشد»)
# ---------------------------------------------------------------------------
import re
gp = 'android/app/build.gradle'
g = open(gp, encoding='utf8').read()
vc = os.environ.get('VERSION_CODE', '1')
vn = os.environ.get('VERSION_NAME', '1.0')
assert re.search(r'applicationId\s+"ir\.flicker\.flanner"', g), 'applicationId با ir.flicker.flanner یکی نیست'
g, n1 = re.subn(r'versionCode\s+\d+', 'versionCode ' + vc, g, count=1)
g, n2 = re.subn(r'versionName\s+"[^"]*"', 'versionName "' + vn + '"', g, count=1)
assert n1 == 1 and n2 == 1, 'versionCode/versionName در build.gradle پیدا نشد'
sign = ('signingConfigs {\n'
        '        flanner {\n'
        '            storeFile file("${rootProject.projectDir}/../debug.keystore")\n'
        '            storePassword "android"\n'
        '            keyAlias "androiddebugkey"\n'
        '            keyPassword "android"\n'
        '            storeType "pkcs12"\n'
        '        }\n'
        '    }\n'
        '    buildTypes {\n'
        '        debug { signingConfig signingConfigs.flanner }')
g, n3 = re.subn(r'buildTypes\s*\{', lambda m: sign, g, count=1)
assert n3 == 1, 'buildTypes در build.gradle پیدا نشد'
open(gp, 'w', encoding='utf8').write(g)
print('versionCode', vc, 'versionName', vn)
