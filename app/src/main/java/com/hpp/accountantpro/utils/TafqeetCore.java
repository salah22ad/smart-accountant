package com.hpp.accountantpro.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * P3-7 (استكمال): نواة التفقيط — منطق صرف بلا اعتماد على أندرويد (قابلة لاختبار JUnit).
 * الأنماط: arabic | latin | south_asian | cjk، وكل الكلمات تأتي من TafqeetWords.
 */
public final class TafqeetCore {

    /** أكبر عدد صحيح قابل للتفقيط (999,999,999,999) — فوقه يُعرض الرقم رقمياً بدل إسقاط الخانات. */
    public static final long MAX_WHOLE = 999999999999L;

    private TafqeetCore() { }

    public static String toWords(TafqeetWords w, double amount) {
        if (w == null) return "";
        if (Double.isNaN(amount) || Double.isInfinite(amount)) amount = 0.0;
        boolean neg = amount < 0;
        amount = Math.abs(amount);

        long whole = (long) Math.floor(amount + 1e-9);
        int frac = (int) Math.round((amount - whole) * 100.0);
        if (frac >= 100) { whole += 1; frac = 0; }

        String mode = (w.mode == null || w.mode.trim().isEmpty()) ? "latin" : w.mode.trim();
        StringBuilder sb = new StringBuilder();
        if (neg) appendWord(sb, w.minus);

        if (whole > MAX_WHOLE) {
            appendWord(sb, String.format(Locale.US, "%,d", whole));
            appendWord(sb, currency(w, mode, whole, 0));
            return squeeze(sb);
        }

        appendWord(sb, whole == 0 ? w.zero : groups(whole, w, mode));
        appendWord(sb, currency(w, mode, whole, 0));

        if (frac > 0) {
            String conn = trim(w.andWord);
            if (conn.isEmpty()) conn = trim(w.join);
            appendWord(sb, conn);
            appendWord(sb, groups(frac, w, mode));
            appendWord(sb, currency(w, mode, frac, 1));
        }
        appendWord(sb, w.onlySuffix);
        return squeeze(sb);
    }

    private static void appendWord(StringBuilder sb, String part) {
        String p = trim(part);
        if (p.isEmpty()) return;
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') sb.append(' ');
        sb.append(p);
    }

    private static String squeeze(StringBuilder sb) {
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static String trim(String s) { return s == null ? "" : s.trim(); }

    private static String item(String[] a, int i) {
        if (a == null || i < 0 || i >= a.length) return "";
        return trim(a[i]);
    }

    private static String sep(TafqeetWords w, String mode) {
        String j = trim(w.join);
        return ("arabic".equals(mode) && !j.isEmpty()) ? (" " + j + " ") : " ";
    }

    private static String join(List<String> parts, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            String v = trim(p);
            if (v.isEmpty()) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(v);
        }
        return sb.toString();
    }

    /** اسم العملة أو الوحدة الفرعية حسب العدد والنمط. part: 0=عملة، 1=وحدة فرعية. */
    private static String currency(TafqeetWords w, String mode, long n, int part) {
        String[] c = w.currency;
        if (c == null || c.length < 6) return "";
        int base = (part == 0) ? 0 : 3;
        String one = item(c, base), two = item(c, base + 1), many = item(c, base + 2);
        if ("arabic".equals(mode)) {
            if (n == 1) return one;
            if (n == 2) return two;
            if (n >= 3 && n <= 10) return many;
            return one;
        }
        if ("cjk".equals(mode)) return one;
        if (n <= 1) return one;
        return many.isEmpty() ? one : many;
    }

    private static String groups(long n, TafqeetWords w, String mode) {
        if (n == 0) return trim(w.zero);
        if ("arabic".equals(mode)) return arabic(n, w);
        if ("south_asian".equals(mode)) return southAsian(n, w);
        if ("cjk".equals(mode)) return cjk(n, w);
        return latin(n, w);
    }

    /** 0..999 */
    private static String three(int n, TafqeetWords w, String mode) {
        List<String> parts = new ArrayList<>();
        int h = n / 100, r = n % 100;
        if (h > 0) parts.add(item(w.hundreds, h));
        if (r >= 20) {
            int t = r / 10, o = r % 10;
            String tensPart = item(w.tens, t);
            if (o > 0) {
                String onePart = item(w.ones, o);
                parts.add(onePart.isEmpty() ? tensPart : onePart + sep(w, mode) + tensPart);
            } else {
                parts.add(tensPart);
            }
        } else if (r > 0) {
            parts.add(item(w.ones, r));
        }
        return join(parts, sep(w, mode));
    }

    private static String arabic(long n, TafqeetWords w) {
        int[] g = new int[4];
        int gi = 0;
        long x = n;
        while (x > 0 && gi < 4) { g[gi] = (int) (x % 1000); x /= 1000; gi++; }
        List<String> parts = new ArrayList<>();
        for (int i = gi - 1; i >= 0; i--) {
            if (g[i] == 0) continue;
            if (i == 0) parts.add(three(g[i], w, "arabic"));
            else if (g[i] == 1) parts.add(item(w.scales, i));
            else if (g[i] == 2) parts.add(item(w.scalesDual, i));
            else if (g[i] <= 10) parts.add(three(g[i], w, "arabic") + " " + item(w.scalesPlural, i));
            else parts.add(three(g[i], w, "arabic") + " " + item(w.scales, i));
        }
        String j = trim(w.join);
        return join(parts, j.isEmpty() ? " " : (" " + j + " "));
    }

    private static String latin(long n, TafqeetWords w) {
        int[] g = new int[4];
        int gi = 0;
        long x = n;
        while (x > 0 && gi < 4) { g[gi] = (int) (x % 1000); x /= 1000; gi++; }
        List<String> parts = new ArrayList<>();
        for (int i = gi - 1; i >= 0; i--) {
            if (g[i] == 0) continue;
            String base = three(g[i], w, "latin");
            if (i == 0) { parts.add(base); continue; }
            String sc = item(w.scales, i);
            parts.add(sc.isEmpty() ? base : base + " " + sc);
        }
        return join(parts, " ");
    }

    private static String southAsian(long n, TafqeetWords w) {
        long crore = n / 10000000L;
        long lakh = (n / 100000L) % 100;
        long thousand = (n / 1000L) % 100;
        long rest = n % 1000;
        List<String> parts = new ArrayList<>();
        if (crore > 0) addScale(parts, crore, w, 3);
        if (lakh > 0) addScale(parts, lakh, w, 2);
        if (thousand > 0) addScale(parts, thousand, w, 1);
        if (rest > 0) parts.add(three((int) rest, w, "south_asian"));
        return join(parts, " ");
    }

    private static void addScale(List<String> parts, long count, TafqeetWords w, int scaleIndex) {
        String num = (count < 1000) ? three((int) count, w, "south_asian") : latin(count, w);
        String sc = item(w.scales, scaleIndex);
        parts.add(sc.isEmpty() ? num : (num + " " + sc));
    }

    private static String cjk(long n, TafqeetWords w) {
        long yi = n / 100000000L;
        long wan = (n / 10000L) % 10000;
        long rest = n % 10000;
        StringBuilder sb = new StringBuilder();
        if (yi > 0) sb.append(cjk4((int) yi, w)).append(item(w.scales, 2));
        if (wan > 0) sb.append(cjk4((int) wan, w)).append(item(w.scales, 1));
        if (rest > 0) {
            if ((wan > 0 && rest < 1000) || (yi > 0 && wan == 0 && rest < 1000)) sb.append(trim(w.zero));
            sb.append(cjk4((int) rest, w));
        }
        return sb.toString();
    }

    private static String cjk4(int g, TafqeetWords w) {
        StringBuilder sb = new StringBuilder();
        int d3 = g / 1000, d2 = (g / 100) % 10, d1 = (g / 10) % 10, d0 = g % 10;
        if (d3 > 0) sb.append(item(w.ones, d3)).append(item(w.cjkUnits, 3));
        if (d2 > 0) sb.append(item(w.ones, d2)).append(item(w.cjkUnits, 2));
        else if (d3 > 0 && (d1 > 0 || d0 > 0)) sb.append(trim(w.zero));
        if (d1 > 0) sb.append(d1 == 1 ? item(w.cjkUnits, 1) : item(w.ones, d1) + item(w.cjkUnits, 1));
        else if (d2 > 0 && d0 > 0) sb.append(trim(w.zero));
        if (d0 > 0) sb.append(item(w.ones, d0));
        return sb.toString();
    }
}
