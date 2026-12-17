package com.hpp.accountantpro.utils;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.core.content.res.ResourcesCompat;

import com.hpp.accountantpro.R;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * فئة مساعدة للعمليات المتعلقة بالواجهة
 * توفر دوال مساعدة للتنسيق وإدارة العرض
 */
public class UIHelper {

    private static final DecimalFormat CURRENCY_FORMAT = createCurrencyFormat();
    private static final DecimalFormat NUMBER_FORMAT = createNumberFormat();

    /**
     * إنشاء تنسيق العملة
     */
    private static final DecimalFormat SMART_AMOUNT_FORMAT = createSmartAmountFormat();

    private static DecimalFormat createCurrencyFormat() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        return new DecimalFormat("#,##0.##", symbols);
    }

    private static DecimalFormat createSmartAmountFormat() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        return new DecimalFormat("#,##0.##", symbols);
    }

    /**
     * تنسيق الفكة الديناميكي المعتمد (المرحلة F.5):
     * 5000.0 -> "5,000" | 5000.5 -> "5,000.5" | 5000.89 -> "5,000.89"
     */
    public static String formatSmartAmount(double value) {
        double rounded = Math.round(value * 100.0) / 100.0;
        if (Math.abs(rounded) < 0.005) {
            return "0";
        }
        return SMART_AMOUNT_FORMAT.format(rounded);
    }

    /**
     * إنشاء تنسيق الأرقام
     */
    private static DecimalFormat createNumberFormat() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        return new DecimalFormat("#,##0", symbols);
    }

    /**
     * تنسيق القيمة كعملة
     */
    public static String formatCurrency(double value) {
        return CURRENCY_FORMAT.format(value);
    }

    /**
     * تنسيق القيمة كعملة (مع PrefsManager)
     */
    public static String formatCurrency(double value, PrefsManager prefs) {
        // يمكن استخدام PrefsManager لتخصيص تنسيق العملة إذا لزم الأمر
        return CURRENCY_FORMAT.format(value);
    }

    /**
     * تنسيق القيمة كعدد صحيح
     */
    public static String formatNumber(double value) {
        return NUMBER_FORMAT.format(value);
    }

    /**
     * تنسيق التاريخ
     */
    public static String formatDate(Date date) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        return sdf.format(date);
    }

    /**
     * تنسيق التاريخ والوقت
     */
    public static String formatDateTime(Date date) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        return sdf.format(date);
    }

    /**
     * تنسيق الوقت النسبي
     */
    public static String formatRelativeTime(long timestamp) {
        return formatRelativeTime(null, timestamp);
    }

    public static String formatRelativeTime(Context context, long timestamp) {
        long now = System.currentTimeMillis();
        long diff = now - timestamp;

        if (diff < 60000) {
            return context != null ? context.getString(R.string.now) : "Now";
        } else if (diff < 3600000) {
            long minutes = diff / 60000;
            return context != null ? context.getString(R.string.time_minutes_ago, (int) minutes) : (minutes + " min ago");
        } else if (diff < 86400000) {
            long hours = diff / 3600000;
            return context != null ? context.getString(R.string.time_hours_ago, (int) hours) : (hours + " hr ago");
        } else if (diff < 604800000) {
            long days = diff / 86400000;
            return context != null ? context.getString(R.string.time_days_ago, (int) days) : (days + " d ago");
        } else {
            return formatDate(new Date(timestamp));
        }
    }

    /**
     * إظهار رسالة توست قصيرة
     */
    public static void showToast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    /**
     * إظهار رسالة توست طويلة
     */
    public static void showLongToast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }

    /**
     * إخفاء لوحة المفاتيح
     */
    public static void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) view.getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    /**
     * إظهار لوحة المفاتيح
     */
    public static void showKeyboard(View view) {
        view.requestFocus();
        InputMethodManager imm = (InputMethodManager) view.getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    /**
     * تحويل الديسيبل إلى لون مناسب
     */
    public static int getStockIndicatorColor(double quantity, double minStock) {
        if (quantity <= 0) {
            return R.color.stockOut;
        } else if (quantity <= minStock) {
            return R.color.stockLow;
        } else {
            return R.color.stockAvailable;
        }
    }

    /**
     * الحصول على لون القيمة المالية
     */
    public static int getAmountColor(double amount) {
        if (amount > 0) {
            return R.color.colorPositive;
        } else if (amount < 0) {
            return R.color.colorNegative;
        } else {
            return R.color.primary_text_color;
        }
    }

    /**
     * التحقق من صحة البريد الإلكتروني
     */
    public static boolean isValidEmail(String email) {
        return email != null && android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches();
    }

    /**
     * التحقق من صحة رقم الهاتف
     */
    public static boolean isValidPhone(String phone) {
        return phone != null && android.util.Patterns.PHONE.matcher(phone).matches() && phone.length() >= 10;
    }

    /**
     * تحويل السعر النصي إلى رقم
     */
    public static double parsePrice(String priceText) {
        return NumericInputHelper.parseDouble(priceText, 0.0);
    }

    /**
     * التحقق من القيمة الفارغة
     */
    public static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * التحقق من القيمة الفارغة مع قيمة افتراضية
     */
    public static String nullToDefault(String value, String defaultValue) {
        return value == null || value.isEmpty() ? defaultValue : value;
    }

    /**
     * تقصير النص الطويل
     */
    public static String truncateText(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 3) + "...";
    }

    /**
     * الحصول على الخط العربي
     */
    public static Typeface getArabicFont(Context context) {
        try {
            return ResourcesCompat.getFont(context, R.font.cairo);
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    /**
     * تنسيق رقم الهاتف للعرض
     */
    public static String formatPhoneNumber(String phone) {
        if (phone == null || phone.length() < 10) {
            return phone;
        }
        // التنسيق: 0123-456-7890
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < phone.length(); i++) {
            if (i > 0 && i % 3 == 0 && i < phone.length() - 1) {
                sb.append("-");
            }
            sb.append(phone.charAt(i));
        }
        return sb.toString();
    }
}
