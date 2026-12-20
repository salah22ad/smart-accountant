package com.hpp.accountantpro.utils;
import com.hpp.accountantpro.utils.AppExecutors;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.CurrencyDao;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.ui.base.BasicActivity;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * محرك اكتشاف العملة الافتراضية للدولة (مطابق لمنطق تطبيق محفظتي مع دعم شامل للعمل أوفلاين وبدون GMS):
 * 1) طبقة GMS FusedLocationProviderClient (getLastLocation السريع ثم getCurrentLocation بمهلة أمان 4 ثوانٍ).
 * 2) طبقة LocationManager الأصيلة في أندرويد (تعمل حتى بدون GMS أو داخل GBox).
 * 3) Geocoder الحديث على أندرويد 13+ (GeocodeListener) مع بديل API 26-32.
 * 4) بديل شبكة الهاتف (TelephonyManager) ثم المنطقة الزمنية (TimeZone -> ISO).
 * 5) تحويل أي كود دولة ISO عالمي عبر java.util.Currency.getInstance(locale) مع تنسيق عربي موحّد.
 * 6) حفظ العملة الأساسية + إضافة الدولار الأمريكي (USD) تلقائياً في Room عند التهيئة الأولى.
 */
public class CountryCurrencyResolver {

    private static final String TAG = "CountryCurrencyResolver";
    private static final long LOCATION_TIMEOUT_MS = 4500L;

    public interface DetectionCallback {
        void onCurrencyDetected(@NonNull CurrencySpec spec);
    }

    public static class CurrencySpec {
        public final String nameAr;
        public final String nameEn;
        public final String codeAr;
        public final String codeEn;
        public final String symbol;
        public final String subunitAr;
        public final String subunitEn;
        public final boolean isLocalFallback;

        public CurrencySpec(String nameAr, String nameEn, String codeAr, String codeEn, String symbol, boolean isLocalFallback) {
            this(nameAr, nameEn, codeAr, codeEn,
                    CurrencySubunitHelper.normalizeSymbol(codeEn, symbol),
                    CurrencySubunitHelper.resolveDefaultSubunit(codeEn, true),
                    CurrencySubunitHelper.resolveDefaultSubunit(codeEn, false),
                    isLocalFallback);
        }

        public CurrencySpec(String nameAr, String nameEn, String codeAr, String codeEn, String symbol,
                            String subunitAr, String subunitEn, boolean isLocalFallback) {
            this.nameAr = nameAr;
            this.nameEn = nameEn;
            this.codeAr = codeAr;
            this.codeEn = codeEn;
            this.symbol = CurrencySubunitHelper.normalizeSymbol(codeEn, symbol);
            this.subunitAr = (subunitAr != null && !subunitAr.trim().isEmpty())
                    ? subunitAr.trim() : CurrencySubunitHelper.resolveDefaultSubunit(codeEn, true);
            this.subunitEn = (subunitEn != null && !subunitEn.trim().isEmpty())
                    ? subunitEn.trim() : CurrencySubunitHelper.resolveDefaultSubunit(codeEn, false);
            this.isLocalFallback = isLocalFallback;
        }

        public String getDisplayName(Context ctx) {
            return isArabic(ctx) ? nameAr : nameEn;
        }

        public String getDisplayCode(Context ctx) {
            return isArabic(ctx) ? codeAr : codeEn;
        }

        public String getDisplaySubunit(Context ctx) {
            return isArabic(ctx) ? subunitAr : subunitEn;
        }
    }

    private static final Map<String, CurrencySpec> COUNTRY_MAP = new HashMap<>();
    private static final Map<String, String> TIMEZONE_TO_ISO = new HashMap<>();

    static {
        COUNTRY_MAP.put("YE", new CurrencySpec("ريال يمني", "Yemeni Rial", "ر.ي", "YER", CurrencySubunitHelper.RIAL_UNICODE_SYMBOL, "فلس", "Fils", false));
        COUNTRY_MAP.put("SA", new CurrencySpec("ريال سعودي", "Saudi Riyal", "ر.س", "SAR", CurrencySubunitHelper.RIAL_UNICODE_SYMBOL, "هللة", "Halala", false));
        COUNTRY_MAP.put("AE", new CurrencySpec("درهم إماراتي", "UAE Dirham", "د.إ", "AED", "د.إ", false));
        COUNTRY_MAP.put("EG", new CurrencySpec("جنيه مصري", "Egyptian Pound", "ج.م", "EGP", "ج.م", false));
        COUNTRY_MAP.put("KW", new CurrencySpec("دينار كويتي", "Kuwaiti Dinar", "د.ك", "KWD", "د.ك", false));
        COUNTRY_MAP.put("QA", new CurrencySpec("ريال قطري", "Qatari Riyal", "ر.ق", "QAR", CurrencySubunitHelper.RIAL_UNICODE_SYMBOL, "درهم", "Dirham", false));
        COUNTRY_MAP.put("OM", new CurrencySpec("ريال عماني", "Omani Rial", "ر.ع", "OMR", CurrencySubunitHelper.RIAL_UNICODE_SYMBOL, "بيسة", "Baisa", false));
        COUNTRY_MAP.put("BH", new CurrencySpec("دينار بحريني", "Bahraini Dinar", "د.ب", "BHD", "د.ب", false));
        COUNTRY_MAP.put("JO", new CurrencySpec("دينار أردني", "Jordanian Dinar", "د.أ", "JOD", "د.أ", false));
        COUNTRY_MAP.put("IQ", new CurrencySpec("دينار عراقي", "Iraqi Dinar", "د.ع", "IQD", "د.ع", false));
        COUNTRY_MAP.put("SD", new CurrencySpec("جنيه سوداني", "Sudanese Pound", "ج.س", "SDG", "ج.س", false));
        COUNTRY_MAP.put("SY", new CurrencySpec("ليرة سورية", "Syrian Pound", "ل.س", "SYP", "ل.س", false));
        COUNTRY_MAP.put("LB", new CurrencySpec("ليرة لبنانية", "Lebanese Pound", "ل.ل", "LBP", "ل.ل", false));
        COUNTRY_MAP.put("MA", new CurrencySpec("درهم مغربي", "Moroccan Dirham", "د.م", "MAD", "د.م", false));
        COUNTRY_MAP.put("DZ", new CurrencySpec("دينار جزائري", "Algerian Dinar", "د.ج", "DZD", "د.ج", false));
        COUNTRY_MAP.put("TN", new CurrencySpec("دينار تونسي", "Tunisian Dinar", "د.ت", "TND", "د.ت", false));
        COUNTRY_MAP.put("LY", new CurrencySpec("دينار ليبي", "Libyan Dinar", "د.ل", "LYD", "د.ل", false));
        COUNTRY_MAP.put("PS", new CurrencySpec("شيكل", "Israeli New Shekel", "ش.ج", "ILS", "₪", false));
        COUNTRY_MAP.put("TR", new CurrencySpec("ليرة تركية", "Turkish Lira", "ل.ت", "TRY", "₺", false));
        COUNTRY_MAP.put("US", new CurrencySpec("دولار أمريكي", "US Dollar", "USD", "USD", "$", false));
        COUNTRY_MAP.put("GB", new CurrencySpec("جنيه إسترليني", "British Pound", "GBP", "GBP", "£", false));
        for (String eu : new String[]{"DE", "FR", "IT", "ES", "NL", "BE", "AT"}) {
            COUNTRY_MAP.put(eu, new CurrencySpec("يورو", "Euro", "EUR", "EUR", "€", false));
        }

        // خريطة المناطق الزمنية كطبقة احتياطية ذكية داخل الحاويات الافتراضية أو الأماكن المغلقة
        TIMEZONE_TO_ISO.put("Asia/Aden", "YE");
        TIMEZONE_TO_ISO.put("Asia/Riyadh", "SA");
        TIMEZONE_TO_ISO.put("Asia/Dubai", "AE");
        TIMEZONE_TO_ISO.put("Africa/Cairo", "EG");
        TIMEZONE_TO_ISO.put("Asia/Kuwait", "KW");
        TIMEZONE_TO_ISO.put("Asia/Qatar", "QA");
        TIMEZONE_TO_ISO.put("Asia/Muscat", "OM");
        TIMEZONE_TO_ISO.put("Asia/Bahrain", "BH");
        TIMEZONE_TO_ISO.put("Asia/Amman", "JO");
        TIMEZONE_TO_ISO.put("Asia/Baghdad", "IQ");
        TIMEZONE_TO_ISO.put("Africa/Khartoum", "SD");
        TIMEZONE_TO_ISO.put("Asia/Damascus", "SY");
        TIMEZONE_TO_ISO.put("Asia/Beirut", "LB");
        TIMEZONE_TO_ISO.put("Africa/Casablanca", "MA");
        TIMEZONE_TO_ISO.put("Africa/Algiers", "DZ");
        TIMEZONE_TO_ISO.put("Africa/Tunis", "TN");
        TIMEZONE_TO_ISO.put("Africa/Tripoli", "LY");
        TIMEZONE_TO_ISO.put("Asia/Gaza", "PS");
        TIMEZONE_TO_ISO.put("Asia/Hebron", "PS");
        TIMEZONE_TO_ISO.put("Europe/Istanbul", "TR");
        TIMEZONE_TO_ISO.put("Asia/Istanbul", "TR");
        TIMEZONE_TO_ISO.put("Europe/London", "GB");
        TIMEZONE_TO_ISO.put("Europe/Berlin", "DE");
        TIMEZONE_TO_ISO.put("Europe/Paris", "FR");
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

    /**
     * يحوّل أي كود دولة ISO (من أي دولة بالعالم) إلى CurrencySpec عبر الخريطة المحسّنة
     * أو مباشرة عبر java.util.Currency.getInstance(locale) كما في منطق تطبيق محفظتي.
     */
    public static CurrencySpec resolveByCountryIso(Context ctx, @Nullable String iso) {
        if (iso == null || iso.trim().length() != 2) {
            return getLocalFallbackSpec(ctx);
        }
        String upper = iso.trim().toUpperCase(Locale.US);
        CurrencySpec preset = COUNTRY_MAP.get(upper);
        if (preset != null) {
            return preset;
        }
        try {
            Locale regionLocale = new Locale.Builder().setRegion(upper).build();
            java.util.Currency jCur = java.util.Currency.getInstance(regionLocale);
            Locale arLocale = Locale.forLanguageTag("ar");
            Locale enLocale = Locale.ENGLISH;

            String nameAr = jCur.getDisplayName(arLocale);
            String nameEn = jCur.getDisplayName(enLocale);
            String isoCode = jCur.getCurrencyCode();
            String symbol = jCur.getSymbol(isArabic(ctx) ? arLocale : enLocale);

            String codeAr = isoCode;
            if (nameAr != null && !nameAr.trim().isEmpty()) {
                String[] parts = nameAr.trim().split("\\s+");
                if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
                    codeAr = parts[0].substring(0, 1) + "." + parts[1].substring(0, 1);
                } else if (nameAr.length() >= 2) {
                    codeAr = nameAr.substring(0, 1) + "." + nameAr.substring(1, 2);
                }
            }
            if ("ر.ي".equals(codeAr) || "ر.س".equals(codeAr) || "ر.ق".equals(codeAr) || "ر.ع".equals(codeAr)) {
                symbol = "﷼";
            }
            return new CurrencySpec(
                    nameAr != null ? nameAr : isoCode,
                    nameEn != null ? nameEn : isoCode,
                    codeAr,
                    isoCode,
                    symbol != null && !symbol.isEmpty() ? symbol : isoCode,
                    false
            );
        } catch (Throwable t) {
            Log.w(TAG, "java.util.Currency lookup failed for ISO=" + upper, t);
            return getLocalFallbackSpec(ctx);
        }
    }

    /**
     * اكتشاف عملة البلد بشكل غير متزامن وآمن (لا يعلّق أبداً بفضل مهلة 4.5 ثوانٍ):
     * FusedLocation (getLastLocation -> getCurrentLocation) -> LocationManager -> Geocoder (API 33+ async) -> Telephony -> TimeZone.
     */
    @SuppressLint("MissingPermission")
    public static void detectCountryCurrencyAsync(@NonNull Context ctx, @NonNull DetectionCallback callback) {
        final Context appCtx = ctx.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicBoolean completed = new AtomicBoolean(false);

        final Runnable finishWithFallback = () -> {
            if (completed.compareAndSet(false, true)) {
                AppExecutors.get().io().execute(() -> {
                    String iso = extractCountryIsoFallbackOnly(appCtx);
                    CurrencySpec spec = resolveByCountryIso(appCtx, iso);
                    mainHandler.post(() -> callback.onCurrencyDetected(spec));
                });
            }
        };

        // مهلة أمان 4.5 ثوانٍ حتى لا يتأخر المستخدم أبداً في الأماكن المغلقة
        mainHandler.postDelayed(finishWithFallback, LOCATION_TIMEOUT_MS);

        // أولاً: محاولة GMS FusedLocationProviderClient إذا كان متاحاً
        if (GmsHelper.isGmsAvailable(appCtx)) {
            try {
                FusedLocationProviderClient fused = LocationServices.getFusedLocationProviderClient(appCtx);
                fused.getLastLocation()
                        .addOnSuccessListener(lastLoc -> {
                            if (lastLoc != null) {
                                resolveLocationToCurrency(appCtx, lastLoc, completed, mainHandler, callback);
                            } else {
                                // إذا لم يوجد موقع مخزّن نطلب موقعاً فورياً خفيفاً
                                try {
                                    fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                                            .addOnSuccessListener(curLoc -> {
                                                if (curLoc != null) {
                                                    resolveLocationToCurrency(appCtx, curLoc, completed, mainHandler, callback);
                                                } else {
                                                    tryNativeLocationOrFallback(appCtx, completed, mainHandler, callback);
                                                }
                                            })
                                            .addOnFailureListener(e -> tryNativeLocationOrFallback(appCtx, completed, mainHandler, callback));
                                } catch (Throwable t) {
                                    tryNativeLocationOrFallback(appCtx, completed, mainHandler, callback);
                                }
                            }
                        })
                        .addOnFailureListener(e -> tryNativeLocationOrFallback(appCtx, completed, mainHandler, callback));
                return;
            } catch (Throwable t) {
                Log.w(TAG, "FusedLocationProvider failed, trying native LocationManager", t);
            }
        }

        // ثانياً: استخدام LocationManager الأصيل في أندرويد (يعمل على هواوي / بدون GMS / GBox)
        tryNativeLocationOrFallback(appCtx, completed, mainHandler, callback);
    }

    @SuppressLint("MissingPermission")
    private static void tryNativeLocationOrFallback(
            @NonNull Context appCtx,
            @NonNull AtomicBoolean completed,
            @NonNull Handler mainHandler,
            @NonNull DetectionCallback callback
    ) {
        if (completed.get()) return;
        Location nativeLoc = null;
        try {
            LocationManager lm = (LocationManager) appCtx.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                for (String provider : new String[]{
                        LocationManager.NETWORK_PROVIDER,
                        LocationManager.GPS_PROVIDER,
                        LocationManager.PASSIVE_PROVIDER
                }) {
                    try {
                        Location loc = lm.getLastKnownLocation(provider);
                        if (loc != null) {
                            nativeLoc = loc;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}

        if (nativeLoc != null) {
            resolveLocationToCurrency(appCtx, nativeLoc, completed, mainHandler, callback);
        } else if (completed.compareAndSet(false, true)) {
            mainHandler.removeCallbacksAndMessages(null);
            AppExecutors.get().io().execute(() -> {
                String iso = extractCountryIsoFallbackOnly(appCtx);
                CurrencySpec spec = resolveByCountryIso(appCtx, iso);
                mainHandler.post(() -> callback.onCurrencyDetected(spec));
            });
        }
    }

    @SuppressWarnings("deprecation")
    private static void resolveLocationToCurrency(
            @NonNull Context appCtx,
            @NonNull Location location,
            @NonNull AtomicBoolean completed,
            @NonNull Handler mainHandler,
            @NonNull DetectionCallback callback
    ) {
        if (completed.get()) return;
        if (!Geocoder.isPresent()) {
            if (completed.compareAndSet(false, true)) {
                mainHandler.removeCallbacksAndMessages(null);
                CurrencySpec spec = resolveByCountryIso(appCtx, extractCountryIsoFallbackOnly(appCtx));
                mainHandler.post(() -> callback.onCurrencyDetected(spec));
            }
            return;
        }

        Geocoder geocoder = new Geocoder(appCtx, Locale.US);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1, new Geocoder.GeocodeListener() {
                    @Override
                    public void onGeocode(@NonNull List<Address> addresses) {
                        if (completed.compareAndSet(false, true)) {
                            mainHandler.removeCallbacksAndMessages(null);
                            String iso = (addresses != null && !addresses.isEmpty()) ? addresses.get(0).getCountryCode() : null;
                            if (iso == null || iso.trim().isEmpty()) {
                                iso = extractCountryIsoFallbackOnly(appCtx);
                            }
                            CurrencySpec spec = resolveByCountryIso(appCtx, iso);
                            mainHandler.post(() -> callback.onCurrencyDetected(spec));
                        }
                    }

                    @Override
                    public void onError(@Nullable String errorMessage) {
                        if (completed.compareAndSet(false, true)) {
                            mainHandler.removeCallbacksAndMessages(null);
                            CurrencySpec spec = resolveByCountryIso(appCtx, extractCountryIsoFallbackOnly(appCtx));
                            mainHandler.post(() -> callback.onCurrencyDetected(spec));
                        }
                    }
                });
            } catch (Throwable t) {
                if (completed.compareAndSet(false, true)) {
                    mainHandler.removeCallbacksAndMessages(null);
                    CurrencySpec spec = resolveByCountryIso(appCtx, extractCountryIsoFallbackOnly(appCtx));
                    mainHandler.post(() -> callback.onCurrencyDetected(spec));
                }
            }
        } else {
            AppExecutors.get().io().execute(() -> {
                String iso = null;
                try {
                    List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        iso = addresses.get(0).getCountryCode();
                    }
                } catch (Throwable ignored) {}
                if (iso == null || iso.trim().isEmpty()) {
                    iso = extractCountryIsoFallbackOnly(appCtx);
                }
                if (completed.compareAndSet(false, true)) {
                    mainHandler.removeCallbacksAndMessages(null);
                    CurrencySpec spec = resolveByCountryIso(appCtx, iso);
                    mainHandler.post(() -> callback.onCurrencyDetected(spec));
                }
            });
        }
    }

    @Nullable
    public static String extractCountryIsoFallbackOnly(@NonNull Context ctx) {
        // 1) شبكة الهاتف أو الشريحة (SIM)
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String netIso = tm.getNetworkCountryIso();
                if (netIso != null && netIso.trim().length() == 2) return netIso.trim().toUpperCase(Locale.US);
                String simIso = tm.getSimCountryIso();
                if (simIso != null && simIso.trim().length() == 2) return simIso.trim().toUpperCase(Locale.US);
            }
        } catch (Throwable ignored) {}

        // 2) المنطقة الزمنية للجهاز (دقيقة جداً حتى في الأماكن المغلقة أو GBox بدون شريحة)
        try {
            String tzId = TimeZone.getDefault().getID();
            if (tzId != null) {
                String mapped = TIMEZONE_TO_ISO.get(tzId);
                if (mapped != null) return mapped;
            }
        } catch (Throwable ignored) {}

        // 3) إقليم اللغة في الجهاز إذا كان صريحاً (مثل ar_YE أو ar_SA)
        try {
            String locCountry = Locale.getDefault().getCountry();
            if (locCountry != null && locCountry.trim().length() == 2) {
                return locCountry.trim().toUpperCase(Locale.US);
            }
        } catch (Throwable ignored) {}

        return null;
    }

    /**
     * يحفظ العملة المختارة كعملة أساسية في Room و PrefsManager،
     * ويضمن وجود الدولار الأمريكي (USD) كعملة ثانية جاهزة كما في تطبيق محفظتي.
     */
    public static void applyBaseCurrencySync(@NonNull Context ctx, @NonNull CurrencySpec spec) {
        String name = spec.getDisplayName(ctx);
        String code = spec.getDisplayCode(ctx);
        String symbol = CurrencySubunitHelper.normalizeSymbol(spec.codeEn, spec.symbol);
        String subunit = spec.getDisplaySubunit(ctx);

        PrefsManager prefs = PrefsManager.getInstance(ctx);
        prefs.saveString(PrefsManager.KEY_CURRENCY_NAME, name);
        prefs.saveString(PrefsManager.KEY_CURRENCY_CODE, code);
        prefs.saveString(PrefsManager.KEY_CURRENCY_SYMBOL, symbol);
        prefs.saveString(PrefsManager.KEY_CURRENCY_SUBUNIT, subunit);

        AppDatabase db = AppDatabase.getDatabase(ctx);
        CurrencyDao dao = db.currencyDao();
        db.runInTransaction(() -> {
            Currency base = dao.getBaseCurrencySync();
            Currency byCode = dao.getCurrencyByCodeSync(code);
            if (byCode != null) {
                dao.clearBaseCurrencyFlags();
                byCode.name = name;
                byCode.symbol = symbol;
                byCode.subunitName = subunit;
                byCode.exchangeRate = 1.0;
                byCode.isBaseCurrency = true;
                byCode.isSynced = false;
                byCode.updatedAt = System.currentTimeMillis();
                dao.update(byCode);
            } else if (base != null) {
                base.name = name;
                base.code = code;
                base.symbol = symbol;
                base.subunitName = subunit;
                base.exchangeRate = 1.0;
                base.isBaseCurrency = true;
                base.isSynced = false;
                base.updatedAt = System.currentTimeMillis();
                dao.update(base);
            } else {
                Currency c = new Currency();
                c.name = name;
                c.code = code;
                c.symbol = symbol;
                c.subunitName = subunit;
                c.exchangeRate = 1.0;
                c.isBaseCurrency = true;
                c.isSynced = false;
                dao.insert(c);
            }

            // ضمان وجود الدولار الأمريكي (USD) مع فكته التلقائية (سنت / Cent)
            if (!"USD".equalsIgnoreCase(code) && !"$".equals(symbol)) {
                Currency usdExisting = dao.getCurrencyByCodeSync("USD");
                if (usdExisting == null) {
                    Currency usd = new Currency();
                    usd.name = isArabic(ctx) ? "دولار أمريكي" : "US Dollar";
                    usd.code = "USD";
                    usd.symbol = "$";
                    usd.subunitName = CurrencySubunitHelper.resolveDefaultSubunit("USD", isArabic(ctx));
                    usd.exchangeRate = 1.0;
                    usd.isBaseCurrency = false;
                    usd.isSynced = false;
                    dao.insert(usd);
                } else if (usdExisting.subunitName == null || usdExisting.subunitName.trim().isEmpty()) {
                    usdExisting.subunitName = CurrencySubunitHelper.resolveDefaultSubunit("USD", isArabic(ctx));
                    usdExisting.isSynced = false;
                    usdExisting.updatedAt = System.currentTimeMillis();
                    dao.update(usdExisting);
                }
            }
        });
    }
}
