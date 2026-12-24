package ir.flicker.flanner;

/* منطق خالص بیدارباش */
public final class WakeLogic {
    public static String fa(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '0' && c <= '9' ? (char) ('۰' + c - '0') : c);
        return b.toString();
    }
    /* dy منفی یعنی بالا؛ speed بر حسب پیکسل بر ثانیه */
    public static boolean dismiss(float dy, float height, float speed) {
        return -dy > height * 0.25f || (-dy > height * 0.08f && speed > 1200f);
    }
    public static boolean powerSnooze(long sinceStartMs, boolean on) { return on && sinceStartMs > 3000; }
}
