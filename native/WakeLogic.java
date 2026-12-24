package ir.flicker.flanner;

import java.util.Locale;

/** منطق خالص (بدون وابستگی به اندروید) بیدارباش؛ در tools/test با JVM آزمون می‌شود. */
final class WakeLogic {
    private WakeLogic() { }

    /** ارقام لاتین → فارسی. */
    static String fa(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= '0' && c <= '9' ? (char) ('\u06f0' + (c - '0')) : c);
        }
        return b.toString();
    }

    static String clock(int h, int m) {
        return fa(String.format(Locale.US, "%02d:%02d", h, m));
    }

    /** dy و vy منفی یعنی رو به بالا. */
    static boolean dismiss(float dy, float h, float vy) {
        float up = -dy;
        return up > h * 0.22f || (vy < -1400f && up > h * 0.06f);
    }

    /** گزینهٔ دکمه: snooze | stop | off → عمل یا رشتهٔ خالی. */
    static String keyAct(String opt) {
        return "snooze".equals(opt) || "stop".equals(opt) ? opt : "";
    }

    /** خاموش‌شدن صفحه با پاور فقط وقتی تعویق است که صفحهٔ بیدارباش دیده می‌شد (یا همین حالا بسته شده) و ۳ ثانیهٔ اول نیست. */
    static boolean powerSnooze(String opt, long now, long startedAt, boolean visible, long visEnd) {
        return "snooze".equals(opt) && now - startedAt >= 3000 && (visible || now - visEnd < 1500);
    }

    static int clampMin(int m) {
        return m < 1 ? 10 : Math.min(m, 60);
    }

    static boolean debounceOk(long now, long last) {
        return now - last >= 1000;
    }
}
