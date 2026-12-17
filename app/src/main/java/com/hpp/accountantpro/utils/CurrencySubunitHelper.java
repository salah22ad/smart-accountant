package com.hpp.accountantpro.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * مساعد الفكة القياسية للعملات واعتماد الرمز البرمجي الموحّد للريال (﷼ - \uFDFC).
 * يعمل بالكامل على JVM (اختبارات JUnit) وأندرويد دون أي تبعيات خارجية.
 */
public final class CurrencySubunitHelper {

    public static final String RIAL_UNICODE_SYMBOL = "\uFDFC"; // ﷼

    private static final Map<String, String[]> CODE_TO_SUBUNIT = new HashMap<>();

    static {
        // {Arabic, English}
        CODE_TO_SUBUNIT.put("YER", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("ر.ي", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("SAR", new String[]{"هللة", "Halala"});
        CODE_TO_SUBUNIT.put("ر.س", new String[]{"هللة", "Halala"});
        CODE_TO_SUBUNIT.put("USD", new String[]{"سنت", "Cent"});
        CODE_TO_SUBUNIT.put("EUR", new String[]{"سنت", "Cent"});
        CODE_TO_SUBUNIT.put("AUD", new String[]{"سنت", "Cent"});
        CODE_TO_SUBUNIT.put("CAD", new String[]{"سنت", "Cent"});
        CODE_TO_SUBUNIT.put("AED", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("د.إ", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("KWD", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("د.ك", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("BHD", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("د.ب", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("JOD", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("د.أ", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("IQD", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("د.ع", new String[]{"فلس", "Fils"});
        CODE_TO_SUBUNIT.put("EGP", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("ج.م", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("SDG", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("ج.س", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("SYP", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("ل.س", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("LBP", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("ل.ل", new String[]{"قرش", "Piastre"});
        CODE_TO_SUBUNIT.put("OMR", new String[]{"بيسة", "Baisa"});
        CODE_TO_SUBUNIT.put("ر.ع", new String[]{"بيسة", "Baisa"});
        CODE_TO_SUBUNIT.put("QAR", new String[]{"درهم", "Dirham"});
        CODE_TO_SUBUNIT.put("ر.ق", new String[]{"درهم", "Dirham"});
        CODE_TO_SUBUNIT.put("TND", new String[]{"مليم", "Millime"});
        CODE_TO_SUBUNIT.put("د.ت", new String[]{"مليم", "Millime"});
        CODE_TO_SUBUNIT.put("LYD", new String[]{"درهم", "Dirham"});
        CODE_TO_SUBUNIT.put("د.ل", new String[]{"درهم", "Dirham"});
        CODE_TO_SUBUNIT.put("MAD", new String[]{"سنتيم", "Centime"});
        CODE_TO_SUBUNIT.put("د.م", new String[]{"سنتيم", "Centime"});
        CODE_TO_SUBUNIT.put("DZD", new String[]{"سنتيم", "Centime"});
        CODE_TO_SUBUNIT.put("د.ج", new String[]{"سنتيم", "Centime"});
        CODE_TO_SUBUNIT.put("TRY", new String[]{"قرش", "Kurus"});
        CODE_TO_SUBUNIT.put("ل.ت", new String[]{"قرش", "Kurus"});
        CODE_TO_SUBUNIT.put("GBP", new String[]{"بنس", "Penny"});
        CODE_TO_SUBUNIT.put("ILS", new String[]{"أغورة", "Agora"});
        CODE_TO_SUBUNIT.put("ش.ج", new String[]{"أغورة", "Agora"});
    }

    private CurrencySubunitHelper() {}

    @NonNull
    public static String resolveDefaultSubunit(@Nullable String currencyCode, boolean arabic) {
        if (currencyCode != null && !currencyCode.trim().isEmpty()) {
            String key = currencyCode.trim();
            String[] pair = CODE_TO_SUBUNIT.get(key);
            if (pair == null) {
                pair = CODE_TO_SUBUNIT.get(key.toUpperCase(Locale.US));
            }
            if (pair != null) {
                return arabic ? pair[0] : pair[1];
            }
        }
        return arabic ? "فلس" : "Cent";
    }

    /**
     * يطبّع رمز العملة ليعتمد الرمز البرمجي للريال (﷼) بدلاً من الاختصارات النصية (ر.ي / ر.س / ر.ق / ر.ع).
     */
    @NonNull
    public static String normalizeSymbol(@Nullable String currencyCode, @Nullable String rawSymbol) {
        String sym = rawSymbol != null ? rawSymbol.trim() : "";
        String code = currencyCode != null ? currencyCode.trim().toUpperCase(Locale.US) : "";

        if ("ر.ي".equals(sym) || "ر.س".equals(sym) || "ر.ق".equals(sym) || "ر.ع".equals(sym)) {
            return RIAL_UNICODE_SYMBOL;
        }
        if (sym.isEmpty() && ("YER".equals(code) || "SAR".equals(code) || "QAR".equals(code) || "OMR".equals(code))) {
            return RIAL_UNICODE_SYMBOL;
        }
        return sym.isEmpty() ? code : sym;
    }

    public static boolean isRialCurrency(@Nullable String codeOrSymbol) {
        if (codeOrSymbol == null) return false;
        String s = codeOrSymbol.trim().toUpperCase(Locale.US);
        return RIAL_UNICODE_SYMBOL.equals(s)
                || "YER".equals(s) || "SAR".equals(s) || "QAR".equals(s) || "OMR".equals(s)
                || "ر.ي".equals(s) || "ر.س".equals(s) || "ر.ق".equals(s) || "ر.ع".equals(s);
    }

    @NonNull
    public static List<String> getStandardSubunitOptions(boolean arabic) {
        if (arabic) {
            return Collections.unmodifiableList(Arrays.asList(
                    "فلس", "هللة", "سنت", "قرش", "بيسة", "مليم", "درهم", "سنتيم", "بنس"
            ));
        }
        return Collections.unmodifiableList(Arrays.asList(
                "Fils", "Halala", "Cent", "Piastre", "Baisa", "Millime", "Dirham", "Centime", "Penny"
        ));
    }
}
