package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.res.Resources;

import com.hpp.accountantpro.R;

/**
 * P3-7: التفقيط موجه بالموارد — كلمات الأرقام والعملات والقواعد كلها في
 * ملفات الترجمة (values وvalues-ar وvalues-fa وvalues-ur وvalues-zh...).
 * إضافة لغة جديدة = ملف موارد جديد فقط، دون لمس هذا الكود.
 * القواعد المدعومة عبر R.string.tafqeet_grammar:
 *   arabic (تثنية/جمع) | latin (إنجليزي/فارسي) | south_asian (لاك/كروور) | cjk (رباعية 万/亿)
 */
public final class Tafqeet {

    private Tafqeet() {}

    public static String toWords(Context ctx, double amount) {
        Resources r = ctx.getResources();
        String mode = r.getString(R.string.tafqeet_grammar);
        String[] ones = r.getStringArray(R.array.tafqeet_ones);            // 0..19
        String[] tens = r.getStringArray(R.array.tafqeet_tens);            // 2..9
        String[] hundreds = r.getStringArray(R.array.tafqeet_hundreds);    // 1..9
        String[] scales = r.getStringArray(R.array.tafqeet_scales);        // ["", s1, s2, s3]
        String[] scalesDual = r.getStringArray(R.array.tafqeet_scales_dual);
        String[] scalesPlural = r.getStringArray(R.array.tafqeet_scales_plural);
        String[] cjkUnits = r.getStringArray(R.array.tafqeet_cjk_units);   // ["", ten, hundred, thousand]
        String[] cur = r.getStringArray(R.array.tafqeet_currency);         // [1,2,many,sub1,sub2,subMany]
        String join = r.getString(R.string.tafqeet_join);
        String minus = r.getString(R.string.tafqeet_minus);
        String zero = r.getString(R.string.tafqeet_zero);
        String only = r.getString(R.string.tafqeet_only_suffix);

        boolean neg = amount < 0;
        amount = Math.abs(amount);
        long whole = (long) amount;
        int frac = (int) Math.round((amount - whole) * 100.0);
        if (frac >= 100) { whole += 1; frac = 0; }

        StringBuilder sb = new StringBuilder();
        if (neg) sb.append(minus);
        sb.append(wholeWord(whole, mode, ones, tens, hundreds, scales,
                scalesDual, scalesPlural, cjkUnits, join, zero));
        sb.append(" ").append(currencyWord(whole, mode, cur));
        if (frac > 0) {
            sb.append(" ").append(join.trim().isEmpty() ? "and" : join).append(" ");
            sb.append(wholeWord(frac, mode, ones, tens, hundreds, scales,
                    scalesDual, scalesPlural, cjkUnits, join, zero));
            sb.append(" ").append(currencyWord(frac, mode,
                    new String[]{cur[3], cur[4], cur[5], cur[3], cur[4], cur[5]}));
        }
        sb.append(" ").append(only);
        return sb.toString();
    }

    private static String currencyWord(long n, String mode, String[] cur) {
        if ("arabic".equals(mode)) {
            if (n == 1) return cur[0];
            if (n == 2) return cur[1];
            if (n >= 3 && n <= 10) return cur[2];
            return cur[0];
        }
        return n == 1 ? cur[0] : cur[2];
    }

    private static String wholeWord(long n, String mode, String[] ones, String[] tens,
                                    String[] hundreds, String[] scales, String[] scalesDual,
                                    String[] scalesPlural, String[] cjkUnits,
                                    String join, String zero) {
        if (n == 0) return zero;
        if ("arabic".equals(mode))
            return arabicGroups(n, ones, tens, hundreds, scales, scalesDual, scalesPlural, join);
        if ("south_asian".equals(mode))
            return southAsianGroups(n, ones, tens, hundreds, scales, join);
        if ("cjk".equals(mode))
            return cjkGroups(n, ones, tens, hundreds, scales, cjkUnits, zero);
        return latinGroups(n, ones, tens, hundreds, scales, join); // latin
    }

    // --- عربي: مجموعات ثلاثية مع تثنية وجمع المضاعفات ---
    private static String arabicGroups(long n, String[] ones, String[] tens, String[] hundreds,
                                       String[] scales, String[] dual, String[] plural, String join) {
        int[] g = new int[4];
        int gi = 0;
        while (n > 0 && gi < 4) { g[gi] = (int) (n % 1000); n /= 1000; gi++; }
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (int i = gi - 1; i >= 0; i--) {
            if (g[i] == 0) continue;
            if (i == 0) parts.add(three(g[i], ones, tens, hundreds, join));
            else if (g[i] == 1) parts.add(scales[i]);
            else if (g[i] == 2) parts.add(dual[i]);
            else if (g[i] <= 10) parts.add(three(g[i], ones, tens, hundreds, join) + " " + plural[i]);
            else parts.add(three(g[i], ones, tens, hundreds, join) + " " + scales[i]);
        }
        return String.join(" " + join + " ", parts);
    }

    // --- لاتيني/فارسي: مجموعات ثلاثية ---
    private static String latinGroups(long n, String[] ones, String[] tens, String[] hundreds,
                                      String[] scales, String join) {
        int[] g = new int[4];
        int gi = 0;
        while (n > 0 && gi < 4) { g[gi] = (int) (n % 1000); n /= 1000; gi++; }
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (int i = gi - 1; i >= 0; i--) {
            if (g[i] == 0) continue;
            String base = three(g[i], ones, tens, hundreds, join.isEmpty() ? " " : join);
            parts.add(i == 0 ? base : base + " " + scales[i]);
        }
        return String.join(" ", parts);
    }

    // --- جنوبي آسيوي (أردية/هندية): ألف ثم لاك/كروور ---
    private static String southAsianGroups(long n, String[] ones, String[] tens, String[] hundreds,
                                           String[] scales, String join) {
        long crore = n / 10000000L;
        long lakh = (n / 100000L) % 100;
        long thousand = (n / 1000L) % 100;
        long rest = n % 1000;
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (crore > 0) parts.add(num2(crore, ones, tens, join) + " " + scales[3]);
        if (lakh > 0) parts.add(num2(lakh, ones, tens, join) + " " + scales[2]);
        if (thousand > 0) parts.add(num2(thousand, ones, tens, join) + " " + scales[1]);
        if (rest > 0) parts.add(three((int) rest, ones, tens, hundreds, join));
        return String.join(" ", parts);
    }

    // --- صيني: مجموعات رباعية (万/亿) ---
    private static String cjkGroups(long n, String[] ones, String[] tens, String[] hundreds,
                                    String[] scales, String[] u, String zero) {
        long yi = n / 100000000L;
        long wan = (n / 10000L) % 10000;
        long rest = n % 10000;
        StringBuilder sb = new StringBuilder();
        if (yi > 0) sb.append(cjk4((int) yi, ones, tens, hundreds, u, zero)).append(scales[2]);
        if (wan > 0) sb.append(cjk4((int) wan, ones, tens, hundreds, u, zero)).append(scales[1]);
        if (rest > 0) {
            if ((wan > 0 && rest < 1000) || (yi > 0 && wan == 0 && rest < 1000)) sb.append(zero);
            sb.append(cjk4((int) rest, ones, tens, hundreds, u, zero));
        }
        return sb.toString();
    }

    private static String cjk4(int g, String[] ones, String[] tens, String[] hundreds,
                               String[] u, String zero) {
        StringBuilder sb = new StringBuilder();
        int d3 = g / 1000, d2 = (g / 100) % 10, d1 = (g / 10) % 10, d0 = g % 10;
        boolean needZero = false;
        if (d3 > 0) { sb.append(ones[d3]).append(u[3]); }
        else if (g > 999) needZero = true;
        if (needZero) sb.append(zero);
        if (d2 > 0) sb.append(ones[d2]).append(u[2]);
        else if (d3 > 0 && (d1 > 0 || d0 > 0)) sb.append(zero);
        if (d1 > 0) sb.append(d1 == 1 ? u[1] : ones[d1] + u[1]);
        else if (d2 > 0 && d0 > 0) sb.append(zero);
        if (d0 > 0) sb.append(ones[d0]);
        return sb.toString();
    }

    private static String num2(long n, String[] ones, String[] tens, String join) {
        if (n < 20) return ones[(int) n];
        int t = (int) (n / 10), o = (int) (n % 10);
        return o > 0 ? ones[o] + " " + join + " " + tens[t] : tens[t];
    }

    private static String three(int n, String[] ones, String[] tens, String[] hundreds, String join) {
        java.util.List<String> p = new java.util.ArrayList<>();
        int h = n / 100, r = n % 100;
        if (h > 0) p.add(hundreds[h]);
        if (r >= 20) {
            int t = r / 10, o = r % 10;
            p.add(o > 0 ? ones[o] + " " + join + " " + tens[t] : tens[t]);
        } else if (r > 0) p.add(ones[r]);
        return String.join(" " + join + " ", p);
    }
}
