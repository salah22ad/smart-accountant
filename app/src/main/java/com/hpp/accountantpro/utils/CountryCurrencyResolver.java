package com.hpp.accountantpro.utils;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.CurrencyDao;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.ui.base.BasicActivity;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * محرك اكتشاف العملة الافتراضية للدولة — يعمل بدقة عالية مع أو بدون خدمات جوجل (GMS)،
 * ويدعم تغيير الموقع عبر Fake GPS / Mock Location أو عبر VPN، إضافة للعمل أوفلاين:
 * 1) أولوية فورية لأحدث موقع مزيّف (isMock) ثم أحدث موقع حقيقي طازج (<= 2 دقيقة).
 * 2) طلب موقع حي بالتوازي من LocationManager (بدون GMS) ومن FusedLocation (عند توفر GMS).
 * 3) تحويل الإحداثيات إلى كود دولة ISO عبر Geocoder ثم HTTPS Reverse Geocode (BigDataCloud -> Nominatim) عند غياب/فشل Geocoder.
 * 4) عند إيقاف GPS أو رفض الإذن أو تأخر الإشارة: فحص HTTPS IP-to-Country (يلتقط اليمن أو دولة الـ VPN فوراً).
 * 5) بديل أوفلاين شامل: شبكة الهاتف (Network ISO) -> الشريحة (SIM ISO) -> المنطقة الزمنية -> إقليم الجهاز -> محلي.
 */
public class CountryCurrencyResolver {

    private static final String TAG = "CountryCurrencyResolver";
    private static final long LOCATION_TIMEOUT_MS = 5500L;
    private static final long GEOCODER_TIMEOUT_MS = 3000L;
    private static final long FRESH_MAX_AGE_MS = 2L * 60L * 1000L;
    private static final long MOCK_MAX_AGE_MS = 5L * 60L * 1000L;
    private static final int HTTP_TIMEOUT_MS = 3500;
    private static final String NOMINATIM_UA = "SafiProAccountant/1.0";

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
        COUNTRY_MAP.put("MR", new CurrencySpec("أوقية موريتانية", "Mauritanian Ouguiya", "أ.م", "MRU", "UM", "خمس", "Khoums", false));
        COUNTRY_MAP.put("SO", new CurrencySpec("شلن صومالي", "Somali Shilling", "ش.ص", "SOS", "Sh", "سنت", "Cent", false));
        COUNTRY_MAP.put("DJ", new CurrencySpec("فرنك جيبوتي", "Djiboutian Franc", "ف.ج", "DJF", "Fdj", "سنتيم", "Centime", false));
        COUNTRY_MAP.put("KM", new CurrencySpec("فرنك قمري", "Comorian Franc", "ف.ق", "KMF", "CF", "سنتيم", "Centime", false));
        COUNTRY_MAP.put("PS", new CurrencySpec("شيكل", "Israeli New Shekel", "ش.ج", "ILS", "₪", false));
        COUNTRY_MAP.put("TR", new CurrencySpec("ليرة تركية", "Turkish Lira", "ل.ت", "TRY", "₺", false));
        COUNTRY_MAP.put("US", new CurrencySpec("دولار أمريكي", "US Dollar", "USD", "USD", "$", false));
        COUNTRY_MAP.put("GB", new CurrencySpec("جنيه إسترليني", "British Pound", "GBP", "GBP", "£", false));

        CurrencySpec euroSpec = new CurrencySpec("يورو", "Euro", "EUR", "EUR", "€", "سنت", "Cent", false);
        for (String eu : new String[]{
                "DE", "FR", "IT", "ES", "NL", "BE", "AT", "PT", "IE", "GR",
                "FI", "LU", "MT", "CY", "EE", "LV", "LT", "SK", "SI", "HR"
        }) {
            COUNTRY_MAP.put(eu, euroSpec);
        }

        // خريطة المناطق الزمنية (طبقة احتياطية شاملة عند العمل أوفلاين وبدون شريحة)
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
        TIMEZONE_TO_ISO.put("Africa/Juba", "SS");
        TIMEZONE_TO_ISO.put("Asia/Damascus", "SY");
        TIMEZONE_TO_ISO.put("Asia/Beirut", "LB");
        TIMEZONE_TO_ISO.put("Africa/Casablanca", "MA");
        TIMEZONE_TO_ISO.put("Africa/Algiers", "DZ");
        TIMEZONE_TO_ISO.put("Africa/Tunis", "TN");
        TIMEZONE_TO_ISO.put("Africa/Tripoli", "LY");
        TIMEZONE_TO_ISO.put("Africa/Nouakchott", "MR");
        TIMEZONE_TO_ISO.put("Africa/Mogadishu", "SO");
        TIMEZONE_TO_ISO.put("Africa/Djibouti", "DJ");
        TIMEZONE_TO_ISO.put("Indian/Comoro", "KM");
        TIMEZONE_TO_ISO.put("Asia/Gaza", "PS");
        TIMEZONE_TO_ISO.put("Asia/Hebron", "PS");
        TIMEZONE_TO_ISO.put("Europe/Istanbul", "TR");
        TIMEZONE_TO_ISO.put("Asia/Istanbul", "TR");
        TIMEZONE_TO_ISO.put("Europe/London", "GB");
        TIMEZONE_TO_ISO.put("Europe/Berlin", "DE");
        TIMEZONE_TO_ISO.put("Europe/Paris", "FR");
        TIMEZONE_TO_ISO.put("Europe/Madrid", "ES");
        TIMEZONE_TO_ISO.put("Europe/Rome", "IT");
        TIMEZONE_TO_ISO.put("Europe/Amsterdam", "NL");
        TIMEZONE_TO_ISO.put("Europe/Brussels", "BE");
        TIMEZONE_TO_ISO.put("Europe/Vienna", "AT");
        TIMEZONE_TO_ISO.put("Europe/Lisbon", "PT");
        TIMEZONE_TO_ISO.put("Europe/Dublin", "IE");
        TIMEZONE_TO_ISO.put("Europe/Athens", "GR");
        TIMEZONE_TO_ISO.put("Europe/Helsinki", "FI");
        TIMEZONE_TO_ISO.put("Europe/Stockholm", "SE");
        TIMEZONE_TO_ISO.put("Europe/Oslo", "NO");
        TIMEZONE_TO_ISO.put("Europe/Copenhagen", "DK");
        TIMEZONE_TO_ISO.put("Europe/Zurich", "CH");
        TIMEZONE_TO_ISO.put("Europe/Warsaw", "PL");
        TIMEZONE_TO_ISO.put("Europe/Moscow", "RU");
        TIMEZONE_TO_ISO.put("Asia/Tokyo", "JP");
        TIMEZONE_TO_ISO.put("Asia/Seoul", "KR");
        TIMEZONE_TO_ISO.put("Asia/Shanghai", "CN");
        TIMEZONE_TO_ISO.put("Asia/Hong_Kong", "HK");
        TIMEZONE_TO_ISO.put("Asia/Kolkata", "IN");
        TIMEZONE_TO_ISO.put("Asia/Calcutta", "IN");
        TIMEZONE_TO_ISO.put("Asia/Karachi", "PK");
        TIMEZONE_TO_ISO.put("Asia/Dhaka", "BD");
        TIMEZONE_TO_ISO.put("Asia/Jakarta", "ID");
        TIMEZONE_TO_ISO.put("Asia/Kuala_Lumpur", "MY");
        TIMEZONE_TO_ISO.put("Asia/Manila", "PH");
        TIMEZONE_TO_ISO.put("Asia/Bangkok", "TH");
        TIMEZONE_TO_ISO.put("Asia/Ho_Chi_Minh", "VN");
        TIMEZONE_TO_ISO.put("Asia/Singapore", "SG");
        TIMEZONE_TO_ISO.put("Asia/Tehran", "IR");
        TIMEZONE_TO_ISO.put("Australia/Sydney", "AU");
        TIMEZONE_TO_ISO.put("Australia/Melbourne", "AU");
        TIMEZONE_TO_ISO.put("America/New_York", "US");
        TIMEZONE_TO_ISO.put("America/Chicago", "US");
        TIMEZONE_TO_ISO.put("America/Denver", "US");
        TIMEZONE_TO_ISO.put("America/Los_Angeles", "US");
        TIMEZONE_TO_ISO.put("America/Toronto", "CA");
        TIMEZONE_TO_ISO.put("America/Mexico_City", "MX");
        TIMEZONE_TO_ISO.put("America/Sao_Paulo", "BR");
        TIMEZONE_TO_ISO.put("America/Argentina/Buenos_Aires", "AR");
        TIMEZONE_TO_ISO.put("Africa/Johannesburg", "ZA");
        TIMEZONE_TO_ISO.put("Africa/Lagos", "NG");
        TIMEZONE_TO_ISO.put("Africa/Nairobi", "KE");
        TIMEZONE_TO_ISO.put("Africa/Addis_Ababa", "ET");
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
     * أو مباشرة عبر java.util.Currency.getInstance(locale) مع كود ISO واضح بلا تصادم.
     */
    public static CurrencySpec resolveByCountryIso(Context ctx, @Nullable String iso) {
        String upper = normalizeValidIso(iso);
        if (upper == null) {
            return getLocalFallbackSpec(ctx);
        }
        CurrencySpec preset = COUNTRY_MAP.get(upper);
        if (preset != null) {
            return preset;
        }
        try {
            Locale regionLocale = new Locale.Builder().setRegion(upper).build();
            java.util.Currency jCur = java.util.Currency.getInstance(regionLocale);
            String isoCode = jCur.getCurrencyCode();
            if (isoCode == null || isoCode.trim().isEmpty() || "XXX".equalsIgnoreCase(isoCode)) {
                return getLocalFallbackSpec(ctx);
            }
            isoCode = isoCode.trim().toUpperCase(Locale.US);

            Locale arLocale = Locale.forLanguageTag("ar");
            Locale enLocale = Locale.ENGLISH;

            String nameAr = jCur.getDisplayName(arLocale);
            String nameEn = jCur.getDisplayName(enLocale);
            String symbol = jCur.getSymbol(isArabic(ctx) ? arLocale : enLocale);
            if (symbol == null || symbol.trim().isEmpty() || symbol.equalsIgnoreCase(isoCode)) {
                String enSym = jCur.getSymbol(enLocale);
                if (enSym != null && !enSym.trim().isEmpty()) {
                    symbol = enSym;
                }
            }
            symbol = CurrencySubunitHelper.normalizeSymbol(isoCode, symbol);

            return new CurrencySpec(
                    (nameAr != null && !nameAr.trim().isEmpty()) ? nameAr.trim() : isoCode,
                    (nameEn != null && !nameEn.trim().isEmpty()) ? nameEn.trim() : isoCode,
                    isoCode,
                    isoCode,
                    (symbol != null && !symbol.trim().isEmpty()) ? symbol.trim() : isoCode,
                    false
            );
        } catch (Throwable t) {
            Log.w(TAG, "java.util.Currency lookup failed for ISO=" + upper, t);
            return getLocalFallbackSpec(ctx);
        }
    }

    /**
     * اكتشاف عملة البلد بشكل غير متزامن وآمن:
     * Mock GPS / Fresh GPS (Native + GMS) -> Reverse Geocode (Geocoder -> BigDataCloud -> Nominatim)
     * -> HTTPS IP-to-Country (يلتقط اليمن أو أي دولة عبر VPN) -> SIM/Network -> TimeZone -> Locale.
     */
    @SuppressLint("MissingPermission")
    public static void detectCountryCurrencyAsync(@NonNull Context ctx, @NonNull DetectionCallback callback) {
        final Context appCtx = ctx.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicBoolean locationPhaseDone = new AtomicBoolean(false);
        final AtomicBoolean callbackDone = new AtomicBoolean(false);
        final AtomicReference<Location> staleCachedRef = new AtomicReference<>(null);

        final Object cleanupLock = new Object();
        final List<CancellationSignal> activeSignals = new ArrayList<>();
        final List<LocationListener> activeListeners = new ArrayList<>();
        final AtomicReference<CancellationTokenSource> gmsCtsRef = new AtomicReference<>(null);

        final LocationManager lm = safeGetLocationManager(appCtx);

        final Runnable[] timeoutHolder = new Runnable[1];

        final Runnable cleanupRequests = () -> {
            synchronized (cleanupLock) {
                if (timeoutHolder[0] != null) {
                    mainHandler.removeCallbacks(timeoutHolder[0]);
                }
                CancellationTokenSource cts = gmsCtsRef.getAndSet(null);
                if (cts != null) {
                    try { cts.cancel(); } catch (Throwable ignored) {}
                }
                for (CancellationSignal sig : activeSignals) {
                    try { sig.cancel(); } catch (Throwable ignored) {}
                }
                activeSignals.clear();
                if (lm != null) {
                    for (LocationListener listener : activeListeners) {
                        try { lm.removeUpdates(listener); } catch (Throwable ignored) {}
                    }
                }
                activeListeners.clear();
            }
        };

        final java.util.function.Consumer<CurrencySpec> finishOnce = spec -> {
            if (callbackDone.compareAndSet(false, true)) {
                cleanupRequests.run();
                CurrencySpec safeSpec = spec != null ? spec : getLocalFallbackSpec(appCtx);
                mainHandler.post(() -> callback.onCurrencyDetected(safeSpec));
            }
        };

        final Runnable finishWithoutFreshLocation = () -> {
            if (!locationPhaseDone.compareAndSet(false, true)) {
                return;
            }
            cleanupRequests.run();
            AppExecutors.get().io().execute(() -> {
                String iso = null;
                if (isNetworkAvailable(appCtx)) {
                    iso = lookupCountryIsoByIpHttp();
                }
                if (iso == null) {
                    Location stale = staleCachedRef.get();
                    if (stale != null) {
                        iso = resolveCoordsToIsoSync(appCtx, stale);
                    }
                }
                if (iso == null) {
                    iso = extractCountryIsoFallbackOnly(appCtx);
                }
                finishOnce.accept(resolveByCountryIso(appCtx, iso));
            });
        };

        final java.util.function.Consumer<Location> finishWithLocation = loc -> {
            if (loc == null) return;
            if (!locationPhaseDone.compareAndSet(false, true)) {
                return;
            }
            cleanupRequests.run();
            resolveLocationThenFinish(appCtx, loc, mainHandler, finishOnce);
        };

        // التحقق من الصلاحية وتفعيل خدمات الموقع
        boolean hasAnyPerm = hasLocationPermission(appCtx);
        boolean hasFinePerm = hasFineLocationPermission(appCtx);
        boolean locEnabled = isLocationServicesEnabled(lm);

        if (!hasAnyPerm || !locEnabled || lm == null) {
            finishWithoutFreshLocation.run();
            return;
        }

        // فحص الموقع المخزّن: إذا كان مزيّفاً (Mock) حديثاً أو طازجاً جداً يُستخدم فوراً
        Location bestCached = getBestNativeLocation(lm);
        if (bestCached != null) {
            long ageMs = getLocationAgeMs(bestCached);
            boolean mockFresh = isMockLocation(bestCached) && ageMs <= MOCK_MAX_AGE_MS;
            boolean realFresh = ageMs <= FRESH_MAX_AGE_MS;
            if (mockFresh || realFresh) {
                finishWithLocation.accept(bestCached);
                return;
            }
            staleCachedRef.set(bestCached);
        }

        // تحضير المزوّدين المتاحين قبل إطلاق الطلبات لتفادي أي سباق في العدّاد
        boolean tryGms = GmsHelper.isGmsAvailable(appCtx);
        List<String> nativeProviders = getAvailableProviders(lm, true, false);
        if (!hasFinePerm) {
            nativeProviders.remove(LocationManager.GPS_PROVIDER);
        }

        int totalProbes = (tryGms ? 1 : 0) + nativeProviders.size();
        if (totalProbes <= 0) {
            finishWithoutFreshLocation.run();
            return;
        }

        final AtomicInteger pendingProbes = new AtomicInteger(totalProbes);

        timeoutHolder[0] = finishWithoutFreshLocation;
        mainHandler.postDelayed(timeoutHolder[0], LOCATION_TIMEOUT_MS);

        // 1) طلب موقع حي عبر GMS FusedLocationProviderClient (إن كان متاحاً)
        if (tryGms) {
            final AtomicBoolean probeDone = new AtomicBoolean(false);
            Runnable markGmsNull = () -> {
                if (probeDone.compareAndSet(false, true) && pendingProbes.decrementAndGet() <= 0) {
                    finishWithoutFreshLocation.run();
                }
            };
            try {
                CancellationTokenSource cts = new CancellationTokenSource();
                synchronized (cleanupLock) {
                    gmsCtsRef.set(cts);
                }
                FusedLocationProviderClient fused = LocationServices.getFusedLocationProviderClient(appCtx);
                int priority = hasFinePerm
                        ? Priority.PRIORITY_HIGH_ACCURACY
                        : Priority.PRIORITY_BALANCED_POWER_ACCURACY;
                fused.getCurrentLocation(priority, cts.getToken())
                        .addOnSuccessListener(curLoc -> {
                            if (curLoc != null && isAcceptableLiveLocation(curLoc)) {
                                if (probeDone.compareAndSet(false, true)) {
                                    finishWithLocation.accept(curLoc);
                                }
                            } else {
                                if (curLoc != null) {
                                    updateStaleIfNewer(staleCachedRef, curLoc);
                                }
                                markGmsNull.run();
                            }
                        })
                        .addOnFailureListener(e -> markGmsNull.run());
            } catch (Throwable t) {
                Log.w(TAG, "FusedLocation getCurrentLocation failed", t);
                markGmsNull.run();
            }
        }

        // 2) طلب موقع حي بالتوازي عبر LocationManager الأصيل (يعمل بدون GMS وبكفاءة على هواوي وGBox وFake GPS)
        for (String provider : nativeProviders) {
            requestNativeProviderFix(appCtx, lm, provider, cleanupLock, activeSignals, activeListeners,
                    locationPhaseDone, pendingProbes, staleCachedRef, finishWithLocation, finishWithoutFreshLocation);
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private static void requestNativeProviderFix(
            @NonNull Context appCtx,
            @NonNull LocationManager lm,
            @NonNull String provider,
            @NonNull Object cleanupLock,
            @NonNull List<CancellationSignal> activeSignals,
            @NonNull List<LocationListener> activeListeners,
            @NonNull AtomicBoolean locationPhaseDone,
            @NonNull AtomicInteger pendingProbes,
            @NonNull AtomicReference<Location> staleCachedRef,
            @NonNull java.util.function.Consumer<Location> finishWithLocation,
            @NonNull Runnable finishWithoutFreshLocation
    ) {
        final AtomicBoolean probeDone = new AtomicBoolean(false);
        final Runnable markNull = () -> {
            if (probeDone.compareAndSet(false, true) && pendingProbes.decrementAndGet() <= 0) {
                finishWithoutFreshLocation.run();
            }
        };

        if (locationPhaseDone.get()) {
            markNull.run();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                CancellationSignal signal = new CancellationSignal();
                synchronized (cleanupLock) {
                    if (locationPhaseDone.get()) {
                        return;
                    }
                    activeSignals.add(signal);
                }
                lm.getCurrentLocation(provider, signal, appCtx.getMainExecutor(), loc -> {
                    if (loc != null && isAcceptableLiveLocation(loc)) {
                        if (probeDone.compareAndSet(false, true)) {
                            finishWithLocation.accept(loc);
                        }
                    } else {
                        if (loc != null) {
                            updateStaleIfNewer(staleCachedRef, loc);
                        }
                        markNull.run();
                    }
                });
            } catch (Throwable t) {
                Log.w(TAG, "Native getCurrentLocation failed for " + provider, t);
                markNull.run();
            }
        } else {
            try {
                LocationListener listener = new LocationListener() {
                    @Override
                    public void onLocationChanged(@NonNull Location loc) {
                        if (isAcceptableLiveLocation(loc)) {
                            if (probeDone.compareAndSet(false, true)) {
                                finishWithLocation.accept(loc);
                            }
                        } else {
                            updateStaleIfNewer(staleCachedRef, loc);
                            markNull.run();
                        }
                    }

                    @Override
                    public void onStatusChanged(String p, int status, Bundle extras) {}

                    @Override
                    public void onProviderEnabled(@NonNull String p) {}

                    @Override
                    public void onProviderDisabled(@NonNull String p) {
                        markNull.run();
                    }
                };
                synchronized (cleanupLock) {
                    if (locationPhaseDone.get()) {
                        return;
                    }
                    activeListeners.add(listener);
                }
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper());
            } catch (Throwable t) {
                Log.w(TAG, "Native requestSingleUpdate failed for " + provider, t);
                markNull.run();
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static void resolveLocationThenFinish(
            @NonNull Context appCtx,
            @NonNull Location location,
            @NonNull Handler mainHandler,
            @NonNull java.util.function.Consumer<CurrencySpec> finishOnce
    ) {
        final double lat = location.getLatitude();
        final double lon = location.getLongitude();

        final Runnable runHttpAndFallback = () -> AppExecutors.get().io().execute(() -> {
            String iso = null;
            if (isNetworkAvailable(appCtx)) {
                iso = lookupCountryIsoByCoordsHttp(lat, lon);
                if (iso == null) {
                    iso = lookupCountryIsoByIpHttp();
                }
            }
            if (iso == null) {
                iso = extractCountryIsoFallbackOnly(appCtx);
            }
            finishOnce.accept(resolveByCountryIso(appCtx, iso));
        });

        boolean geocoderPresent = false;
        try {
            geocoderPresent = Geocoder.isPresent();
        } catch (Throwable ignored) {}

        if (!geocoderPresent) {
            runHttpAndFallback.run();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            final AtomicBoolean geoDone = new AtomicBoolean(false);
            final Runnable geoTimeout = () -> {
                if (geoDone.compareAndSet(false, true)) {
                    runHttpAndFallback.run();
                }
            };
            mainHandler.postDelayed(geoTimeout, GEOCODER_TIMEOUT_MS);
            try {
                Geocoder geocoder = new Geocoder(appCtx, Locale.US);
                geocoder.getFromLocation(lat, lon, 1, new Geocoder.GeocodeListener() {
                    @Override
                    public void onGeocode(@NonNull List<Address> addresses) {
                        if (!geoDone.compareAndSet(false, true)) return;
                        mainHandler.removeCallbacks(geoTimeout);
                        String iso = (addresses != null && !addresses.isEmpty())
                                ? normalizeValidIso(addresses.get(0).getCountryCode())
                                : null;
                        if (iso != null) {
                            finishOnce.accept(resolveByCountryIso(appCtx, iso));
                        } else {
                            runHttpAndFallback.run();
                        }
                    }

                    @Override
                    public void onError(@Nullable String errorMessage) {
                        if (!geoDone.compareAndSet(false, true)) return;
                        mainHandler.removeCallbacks(geoTimeout);
                        runHttpAndFallback.run();
                    }
                });
            } catch (Throwable t) {
                if (geoDone.compareAndSet(false, true)) {
                    mainHandler.removeCallbacks(geoTimeout);
                    runHttpAndFallback.run();
                }
            }
        } else {
            AppExecutors.get().io().execute(() -> {
                String iso = resolveCoordsToIsoSync(appCtx, location);
                if (iso == null && isNetworkAvailable(appCtx)) {
                    iso = lookupCountryIsoByIpHttp();
                }
                if (iso == null) {
                    iso = extractCountryIsoFallbackOnly(appCtx);
                }
                finishOnce.accept(resolveByCountryIso(appCtx, iso));
            });
        }
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static String resolveCoordsToIsoSync(@NonNull Context appCtx, @NonNull Location location) {
        double lat = location.getLatitude();
        double lon = location.getLongitude();

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                if (Geocoder.isPresent()) {
                    Geocoder geocoder = new Geocoder(appCtx, Locale.US);
                    List<Address> addresses = geocoder.getFromLocation(lat, lon, 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        String iso = normalizeValidIso(addresses.get(0).getCountryCode());
                        if (iso != null) return iso;
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (isNetworkAvailable(appCtx)) {
            return lookupCountryIsoByCoordsHttp(lat, lon);
        }
        return null;
    }

    /**
     * Reverse Geocoding عبر HTTPS بدون GMS وبدون مفتاح API.
     */
    @Nullable
    private static String lookupCountryIsoByCoordsHttp(double lat, double lon) {
        String bdcUrl = String.format(
                Locale.US,
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.5f&longitude=%.5f&localityLanguage=en",
                lat, lon
        );
        String bdcBody = httpGetString(bdcUrl, null);
        if (bdcBody != null) {
            try {
                String iso = normalizeValidIso(new JSONObject(bdcBody).optString("countryCode", null));
                if (iso != null) return iso;
            } catch (Throwable ignored) {}
        }

        String nomUrl = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.5f&lon=%.5f&zoom=3&addressdetails=1",
                lat, lon
        );
        String nomBody = httpGetString(nomUrl, NOMINATIM_UA);
        if (nomBody != null) {
            try {
                JSONObject addr = new JSONObject(nomBody).optJSONObject("address");
                if (addr != null) {
                    String iso = normalizeValidIso(addr.optString("country_code", null));
                    if (iso != null) return iso;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    /**
     * اكتشاف الدولة من عنوان IP عبر HTTPS (يعمل بدون GMS وبدون GPS ويلتقط تغيير الدولة عبر VPN).
     */
    @Nullable
    private static String lookupCountryIsoByIpHttp() {
        String bdcBody = httpGetString("https://api.bigdatacloud.net/data/reverse-geocode-client?localityLanguage=en", null);
        if (bdcBody != null) {
            try {
                String iso = normalizeValidIso(new JSONObject(bdcBody).optString("countryCode", null));
                if (iso != null) return iso;
            } catch (Throwable ignored) {}
        }

        String geoBody = httpGetString("https://get.geojs.io/v1/ip/country.json", null);
        if (geoBody != null) {
            try {
                String iso = normalizeValidIso(new JSONObject(geoBody).optString("country", null));
                if (iso != null) return iso;
            } catch (Throwable ignored) {}
        }

        String ipWhoBody = httpGetString("https://ipwho.is/", null);
        if (ipWhoBody != null) {
            try {
                JSONObject obj = new JSONObject(ipWhoBody);
                if (obj.optBoolean("success", true)) {
                    String iso = normalizeValidIso(obj.optString("country_code", null));
                    if (iso != null) return iso;
                }
            } catch (Throwable ignored) {}
        }

        String ipApiBody = httpGetString("https://ipapi.co/country/", NOMINATIM_UA);
        return normalizeValidIso(ipApiBody);
    }

    @Nullable
    private static String httpGetString(@NonNull String urlStr, @Nullable String userAgent) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(HTTP_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/json, text/plain");
            if (userAgent != null && !userAgent.isEmpty()) {
                conn.setRequestProperty("User-Agent", userAgent);
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            InputStream is = conn.getInputStream();
            if (is == null) return null;
            reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[1024];
            int len;
            while ((len = reader.read(buf)) != -1) {
                sb.append(buf, 0, len);
                if (sb.length() > 32768) break;
            }
            return sb.toString();
        } catch (Throwable t) {
            Log.w(TAG, "HTTP GET failed for " + urlStr + ": " + t.getMessage());
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Throwable ignored) {}
            }
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    @Nullable
    private static LocationManager safeGetLocationManager(@NonNull Context ctx) {
        try {
            return (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressLint("MissingPermission")
    @Nullable
    private static Location getBestNativeLocation(@NonNull LocationManager lm) {
        Location best = null;
        for (String provider : getAvailableProviders(lm, false, true)) {
            try {
                Location loc = lm.getLastKnownLocation(provider);
                if (loc != null && isBetterCandidate(loc, best)) {
                    best = loc;
                }
            } catch (Throwable ignored) {}
        }
        return best;
    }

    private static List<String> getAvailableProviders(@NonNull LocationManager lm, boolean enabledOnly, boolean includePassive) {
        List<String> out = new ArrayList<>();
        try {
            List<String> all = lm.getAllProviders();
            if (all == null) return out;
            List<String> preferred = new ArrayList<>();
            preferred.add(LocationManager.GPS_PROVIDER);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                preferred.add(LocationManager.FUSED_PROVIDER);
            }
            preferred.add(LocationManager.NETWORK_PROVIDER);
            if (includePassive) {
                preferred.add(LocationManager.PASSIVE_PROVIDER);
            }
            for (String p : preferred) {
                if (!all.contains(p)) continue;
                if (enabledOnly) {
                    try {
                        if (!lm.isProviderEnabled(p)) continue;
                    } catch (Throwable ignored) {
                        continue;
                    }
                }
                out.add(p);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static boolean isBetterCandidate(@NonNull Location candidate, @Nullable Location current) {
        if (current == null) return true;
        long candAge = getLocationAgeMs(candidate);
        long curAge = getLocationAgeMs(current);
        boolean candMockFresh = isMockLocation(candidate) && candAge <= MOCK_MAX_AGE_MS;
        boolean curMockFresh = isMockLocation(current) && curAge <= MOCK_MAX_AGE_MS;
        if (candMockFresh && !curMockFresh) return true;
        if (curMockFresh && !candMockFresh) return false;
        return candAge < curAge;
    }

    private static void updateStaleIfNewer(@NonNull AtomicReference<Location> ref, @NonNull Location candidate) {
        Location cur = ref.get();
        if (isBetterCandidate(candidate, cur)) {
            ref.compareAndSet(cur, candidate);
        }
    }

    private static boolean isAcceptableLiveLocation(@NonNull Location loc) {
        long ageMs = getLocationAgeMs(loc);
        return (isMockLocation(loc) && ageMs <= MOCK_MAX_AGE_MS) || ageMs <= FRESH_MAX_AGE_MS;
    }

    @SuppressWarnings("deprecation")
    private static boolean isMockLocation(@NonNull Location loc) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                return loc.isMock();
            }
            return loc.isFromMockProvider();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long getLocationAgeMs(@NonNull Location loc) {
        try {
            long elapsedNanos = loc.getElapsedRealtimeNanos();
            if (elapsedNanos > 0L) {
                long diffNanos = SystemClock.elapsedRealtimeNanos() - elapsedNanos;
                if (diffNanos >= 0L) {
                    return diffNanos / 1_000_000L;
                }
            }
        } catch (Throwable ignored) {}
        long timeMs = loc.getTime();
        if (timeMs > 0L) {
            long diffMs = System.currentTimeMillis() - timeMs;
            if (diffMs >= -60_000L) {
                return Math.max(0L, diffMs);
            }
        }
        return Long.MAX_VALUE;
    }

    private static boolean hasLocationPermission(@NonNull Context ctx) {
        return hasFineLocationPermission(ctx)
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean hasFineLocationPermission(@NonNull Context ctx) {
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean isLocationServicesEnabled(@Nullable LocationManager lm) {
        if (lm == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isNetworkAvailable(@NonNull Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                            || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            );
        } catch (Throwable ignored) {
            return true;
        }
    }

    @Nullable
    private static String normalizeValidIso(@Nullable String raw) {
        if (raw == null) return null;
        String s = raw.trim().toUpperCase(Locale.US);
        if (s.length() != 2) return null;
        char c0 = s.charAt(0);
        char c1 = s.charAt(1);
        if (c0 < 'A' || c0 > 'Z' || c1 < 'A' || c1 > 'Z') return null;
        if ("XX".equals(s) || "ZZ".equals(s)) return null;
        return s;
    }

    @Nullable
    public static String extractCountryIsoFallbackOnly(@NonNull Context ctx) {
        // 1) شبكة الهاتف أو الشريحة (SIM)
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String netIso = normalizeValidIso(tm.getNetworkCountryIso());
                if (netIso != null) return netIso;
                String simIso = normalizeValidIso(tm.getSimCountryIso());
                if (simIso != null) return simIso;
            }
        } catch (Throwable ignored) {}

        // 2) المنطقة الزمنية للجهاز (دقيقة جداً أوفلاين وبدون شريحة)
        try {
            String tzId = TimeZone.getDefault().getID();
            if (tzId != null) {
                String mapped = normalizeValidIso(TIMEZONE_TO_ISO.get(tzId));
                if (mapped != null) return mapped;
            }
        } catch (Throwable ignored) {}

        // 3) إقليم اللغة في الجهاز إذا كان صريحاً (مثل ar_YE أو ar_SA)
        try {
            String locCountry = normalizeValidIso(Locale.getDefault().getCountry());
            if (locCountry != null) return locCountry;
        } catch (Throwable ignored) {}

        return null;
    }

    /**
     * يحفظ اختيار العرض دون إنشاء أي عملة في قاعدة البيانات المحلية.
     */
    public static void saveCurrencyPreferences(@NonNull Context ctx, @NonNull CurrencySpec spec) {
        String name = spec.getDisplayName(ctx);
        String code = spec.getDisplayCode(ctx);
        String symbol = CurrencySubunitHelper.normalizeSymbol(spec.codeEn, spec.symbol);
        String subunit = spec.getDisplaySubunit(ctx);

        PrefsManager prefs = PrefsManager.getInstance(ctx);
        prefs.saveString(PrefsManager.KEY_CURRENCY_NAME, name);
        prefs.saveString(PrefsManager.KEY_CURRENCY_CODE, code);
        prefs.saveString(PrefsManager.KEY_CURRENCY_SYMBOL, symbol);
        prefs.saveString(PrefsManager.KEY_CURRENCY_SUBUNIT, subunit);
    }

    public static void applyBaseCurrencySync(@NonNull Context ctx, @NonNull CurrencySpec spec) {
        saveCurrencyPreferences(ctx, spec);
        String name = spec.getDisplayName(ctx);
        String code = spec.getDisplayCode(ctx);
        String symbol = CurrencySubunitHelper.normalizeSymbol(spec.codeEn, spec.symbol);
        String subunit = spec.getDisplaySubunit(ctx);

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
                c.id = "cur_base";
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
                    usd.id = "cur_usd";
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
