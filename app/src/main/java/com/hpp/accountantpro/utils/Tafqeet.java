package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.res.Resources;

import com.hpp.accountantpro.R;

/**
 * P3-7 (استكمال): واجهة التفقيط الموجهة بالموارد — الكلمات كلها في tafqeet.xml
 * لكل لغة (values / -ar / -fa / -ur / -zh). إضافة لغة = ملف موارد فقط.
 * المنطق في TafqeetCore (قابل لاختبار JUnit)، وهذه الطبقة تقرأ الموارد فقط.
 */
public final class Tafqeet {

    private Tafqeet() { }

    /** يبني حاوية الكلمات من موارد اللغة الحالية للتطبيق. */
    public static TafqeetWords wordsFor(Context ctx) {
        Resources r = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(ctx).getResources();
        TafqeetWords w = new TafqeetWords();
        w.mode = r.getString(R.string.tafqeet_grammar);
        w.join = r.getString(R.string.tafqeet_join);
        w.andWord = r.getString(R.string.tafqeet_and);
        w.minus = r.getString(R.string.tafqeet_minus);
        w.zero = r.getString(R.string.tafqeet_zero);
        w.onlySuffix = r.getString(R.string.tafqeet_only_suffix);
        w.ones = r.getStringArray(R.array.tafqeet_ones);
        w.tens = r.getStringArray(R.array.tafqeet_tens);
        w.hundreds = r.getStringArray(R.array.tafqeet_hundreds);
        w.scales = r.getStringArray(R.array.tafqeet_scales);
        w.scalesDual = r.getStringArray(R.array.tafqeet_scales_dual);
        w.scalesPlural = r.getStringArray(R.array.tafqeet_scales_plural);
        w.cjkUnits = r.getStringArray(R.array.tafqeet_cjk_units);
        w.currency = r.getStringArray(R.array.tafqeet_currency);
        return w;
    }

    /** تفقيط بعملة الموارد الافتراضية. */
    public static String toWords(Context ctx, double amount) {
        return TafqeetCore.toWords(wordsFor(ctx), amount);
    }

    /**
     * تفقيط بعملة المنشأة (اختياري): [مفرد، مثنى، جمع، مفرد فرعي، مثنى فرعي، جمع فرعي].
     * أي عنصر أقل من 3 عناصر يُتجاهل ويُستخدم مورد tafqeet_currency.
     */
    public static String toWords(Context ctx, double amount, String[] currency) {
        TafqeetWords w = wordsFor(ctx);
        if (currency != null && currency.length >= 3) {
            String one = currency[0] == null ? "" : currency[0];
            String two = (currency.length > 1 && currency[1] != null) ? currency[1] : one;
            String many = (currency.length > 2 && currency[2] != null) ? currency[2] : one;
            String s1 = (currency.length > 3 && currency[3] != null) ? currency[3] : one;
            String s2 = (currency.length > 4 && currency[4] != null) ? currency[4] : s1;
            String s3 = (currency.length > 5 && currency[5] != null) ? currency[5] : s1;
            w.currency = new String[]{one, two, many, s1, s2, s3};
        }
        return TafqeetCore.toWords(w, amount);
    }
}
