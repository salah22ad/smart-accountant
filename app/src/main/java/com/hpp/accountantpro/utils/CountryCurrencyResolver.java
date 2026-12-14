package com.hpp.accountantpro.utils;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.CurrencyDao;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.ui.base.BasicActivity;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * يحدد العملة الافتراضية للدولة (الاسم، الكود، الرمز) من كود الدولة ISO أو الموقع الجغرافي،
 * مع الرجوع التلقائي إلى العملة الافتراضية "محلي" عند عدم توفر GMS أو رفض الموقع.
 */
public class CountryCurrencyResolver {

    public static class CurrencySpec {
        public final String nameAr;
        public final String nameEn;
        public final String codeAr;
        public final String codeEn;
        public final String symbol;
        public final boolean isLocalFallback;

        public CurrencySpec(String nameAr, String nameEn, String codeAr, String codeEn, String symbol, boolean isLocalFallback) {
            this.nameAr = nameAr;
            this.nameEn = nameEn;
            this.codeAr = codeAr;
            this.codeEn = codeEn;
            this.symbol = symbol;
            this.isLocalFallback = isLocalFallback;
        }

        public String getDisplayName(Context ctx) {
            return isArabic(ctx) ? nameAr : nameEn;
        }

        public String getDisplayCode(Context ctx) {
            return isArabic(ctx) ? codeAr : codeEn;
        }
    }

    private static final Map<String, CurrencySpec> COUNTRY_MAP = new HashMap<>();

    static {
        COUNTRY_MAP.put("YE", new CurrencySpec("\u0631\u064a\u0627\u0644 \u064a\u0645\u0646\u064a", "Yemeni Rial", "\u0631.\u064a", "YER", "\ufdfc", false));
        COUNTRY_MAP.put("SA", new CurrencySpec("\u0631\u064a\u0627\u0644 \u0633\u0639\u0648\u062f\u064a", "Saudi Riyal", "\u0631.\u0633", "SAR", "\ufdfc", false));
        COUNTRY_MAP.put("AE", new CurrencySpec("\u062f\u0631\u0647\u0645 \u0625\u0645\u0627\u0631\u0627\u062a\u064a", "UAE Dirham", "\u062f.\u0625", "AED", "\u062f.\u0625", false));
        COUNTRY_MAP.put("EG", new CurrencySpec("\u062c\u0646\u064a\u0647 \u0645\u0635\u0631\u064a", "Egyptian Pound", "\u062c.\u0645", "EGP", "\u062c.\u0645", false));
        COUNTRY_MAP.put("KW", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u0643\u0648\u064a\u062a\u064a", "Kuwaiti Dinar", "\u062f.\u0643", "KWD", "\u062f.\u0643", false));
        COUNTRY_MAP.put("QA", new CurrencySpec("\u0631\u064a\u0627\u0644 \u0642\u0637\u0631\u064a", "Qatari Riyal", "\u0631.\u0642", "QAR", "\u0631.\u0642", false));
        COUNTRY_MAP.put("OM", new CurrencySpec("\u0631\u064a\u0627\u0644 \u0639\u0645\u0627\u0646\u064a", "Omani Rial", "\u0631.\u0639", "OMR", "\u0631.\u0639", false));
        COUNTRY_MAP.put("BH", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u0628\u062d\u0631\u064a\u0646\u064a", "Bahraini Dinar", "\u062f.\u0628", "BHD", "\u062f.\u0628", false));
        COUNTRY_MAP.put("JO", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u0623\u0631\u062f\u0646\u064a", "Jordanian Dinar", "\u062f.\u0623", "JOD", "\u062f.\u0623", false));
        COUNTRY_MAP.put("IQ", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u0639\u0631\u0627\u0642\u064a", "Iraqi Dinar", "\u062f.\u0639", "IQD", "\u062f.\u0639", false));
        COUNTRY_MAP.put("SD", new CurrencySpec("\u062c\u0646\u064a\u0647 \u0633\u0648\u062f\u0627\u0646\u064a", "Sudanese Pound", "\u062c.\u0633", "SDG", "\u062c.\u0633", false));
        COUNTRY_MAP.put("SY", new CurrencySpec("\u0644\u064a\u0631\u0629 \u0633\u0648\u0631\u064a\u0629", "Syrian Pound", "\u0644.\u0633", "SYP", "\u0644.\u0633", false));
        COUNTRY_MAP.put("LB", new CurrencySpec("\u0644\u064a\u0631\u0629 \u0644\u0628\u0646\u0627\u0646\u064a\u0629", "Lebanese Pound", "\u0644.\u0644", "LBP", "\u0644.\u0644", false));
        COUNTRY_MAP.put("MA", new CurrencySpec("\u062f\u0631\u0647\u0645 \u0645\u063a\u0631\u0628\u064a", "Moroccan Dirham", "\u062f.\u0645", "MAD", "\u062f.\u0645", false));
        COUNTRY_MAP.put("DZ", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u062c\u0632\u0627\u0626\u0631\u064a", "Algerian Dinar", "\u062f.\u062c", "DZD", "\u062f.\u062c", false));
        COUNTRY_MAP.put("TN", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u062a\u0648\u0646\u0633\u064a", "Tunisian Dinar", "\u062f.\u062a", "TND", "\u062f.\u062a", false));
        COUNTRY_MAP.put("LY", new CurrencySpec("\u062f\u064a\u0646\u0627\u0631 \u0644\u064a\u0628\u064a", "Libyan Dinar", "\u062f.\u0644", "LYD", "\u062f.\u0644", false));
        COUNTRY_MAP.put("TR", new CurrencySpec("\u0644\u064a\u0631\u0629 \u062a\u0631\u0643\u064a\u0629", "Turkish Lira", "\u0644.\u062a", "TRY", "\u20ba", false));
        COUNTRY_MAP.put("US", new CurrencySpec("\u062f\u0648\u0644\u0627\u0631 \u0623\u0645\u0631\u064a\u0643\u064a", "US Dollar", "USD", "USD", "$", false));
        COUNTRY_MAP.put("GB", new CurrencySpec("\u062c\u0646\u064a\u0647 \u0625\u0633\u062a\u0631\u0644\u064a\u0646\u064a", "British Pound", "GBP", "GBP", "\u00a3", false));
        for (String eu : new String[]{"DE", "FR", "IT", "ES", "NL", "BE", "AT"}) {
            COUNTRY_MAP.put(eu, new CurrencySpec("\u064a\u0648\u0631\u0648", "Euro", "EUR", "EUR", "\u20ac", false));
        }
    }

    private static boolean isArabic(Context ctx) {
        String lang = BasicActivity.getSavedLanguage(ctx);
        if ("ar".equals(lang)) return true;
        if ("en".equals(lang)) return false;
        return "ar".equalsIgnoreCase(Locale.getDefault().getLanguage());
    }

    public static CurrencySpec getLocalFallbackSpec(Context ctx) {
        return new CurrencySpec(
                ctx.getString(R.string.local_currency_name),
                "Local",
                ctx.getString(R.string.local_currency_code),
                "LOC",
                ctx.getString(R.string.local_currency_symbol),
                true
        );
    }

    public static CurrencySpec resolveByCountryIso(Context ctx, @Nullable String iso) {
        if (iso != null && !iso.trim().isEmpty()) {
            CurrencySpec spec = COUNTRY_MAP.get(iso.trim().toUpperCase(Locale.US));
            if (spec != null) return spec;
        }
        return getLocalFallbackSpec(ctx);
    }

    @Nullable
    public static String extractCountryIsoFromLocation(Context ctx, @Nullable Location location) {
        if (location != null) {
            try {
                Geocoder geocoder = new Geocoder(ctx, Locale.US);
                List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                if (addresses != null && !addresses.isEmpty()) {
                    String iso = addresses.get(0).getCountryCode();
                    if (iso != null && !iso.trim().isEmpty()) {
                        return iso.trim().toUpperCase(Locale.US);
                    }
                }
            } catch (Exception ignored) {}
        }
        // احتياطي عبر شبكة الهاتف إذا لم يتوفر Geocoder أو GPS
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String netIso = tm.getNetworkCountryIso();
                if (netIso != null && netIso.length() == 2) return netIso.toUpperCase(Locale.US);
                String simIso = tm.getSimCountryIso();
                if (simIso != null && simIso.length() == 2) return simIso.toUpperCase(Locale.US);
            }
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * يحفظ العملة المختارة كعملة أساسية في Room و PrefsManager بأمان (يُستدعى على خيط خلفي).
     */
    public static void applyBaseCurrencySync(@NonNull Context ctx, @NonNull CurrencySpec spec) {
        String name = spec.getDisplayName(ctx);
        String code = spec.getDisplayCode(ctx);
        String symbol = spec.symbol;

        PrefsManager prefs = PrefsManager.getInstance(ctx);
        prefs.saveString(PrefsManager.KEY_CURRENCY_NAME, name);
        prefs.saveString(PrefsManager.KEY_CURRENCY_CODE, code);
        prefs.saveString(PrefsManager.KEY_CURRENCY_SYMBOL, symbol);

        AppDatabase db = AppDatabase.getDatabase(ctx);
        CurrencyDao dao = db.currencyDao();
        db.runInTransaction(() -> {
            Currency base = dao.getBaseCurrencySync();
            Currency byCode = dao.getCurrencyByCodeSync(code);
            if (byCode != null) {
                dao.clearBaseCurrencyFlags();
                byCode.name = name;
                byCode.symbol = symbol;
                byCode.exchangeRate = 1.0;
                byCode.isBaseCurrency = true;
                byCode.updatedAt = System.currentTimeMillis();
                dao.update(byCode);
            } else if (base != null) {
                base.name = name;
                base.code = code;
                base.symbol = symbol;
                base.exchangeRate = 1.0;
                base.isBaseCurrency = true;
                base.updatedAt = System.currentTimeMillis();
                dao.update(base);
            } else {
                Currency c = new Currency();
                c.name = name;
                c.code = code;
                c.symbol = symbol;
                c.exchangeRate = 1.0;
                c.isBaseCurrency = true;
                dao.insert(c);
            }
        });
    }
}
