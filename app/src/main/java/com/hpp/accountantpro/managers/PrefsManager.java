package com.hpp.accountantpro.managers;

import android.content.Context;
import android.content.SharedPreferences;

public class PrefsManager {
    private static final String PREF_NAME = "AccountantProPrefs";
    private static PrefsManager instance;
    private final SharedPreferences prefs;

    // --- بيانات المنشأة ---
    public static final String KEY_SHOP_NAME_AR = "shop_name_ar";
    public static final String KEY_SHOP_NAME_EN = "shop_name_en";
    public static final String KEY_ADDRESS = "shop_address";
    public static final String KEY_PHONE = "shop_phone";
    public static final String KEY_TAX_NUMBER = "tax_number";
    public static final String KEY_CR_NUMBER = "cr_number";
    public static final String KEY_LOGO_PATH = "shop_logo_path";
    public static final String KEY_STAMP_PATH = "shop_stamp_path";
    public static final String KEY_SIGNATURE_PATH = "shop_signature_path";

    // --- إعدادات الفاتورة ---
    public static final String KEY_SHOW_CURRENT_BALANCE = "show_current_balance";
    public static final String KEY_PREVENT_SELL_BELOW_COST = "prevent_sell_below_cost";
    public static final String KEY_ALLOW_NEGATIVE_STOCK = "allow_negative_stock";
    public static final String KEY_ALLOW_RETURN_NO_INVOICE = "allow_return_no_invoice";

    // --- إعدادات الطباعة (تحديث شامل حسب ملفك) ---
    public static final String KEY_PRINTER_TYPE = "printer_type"; // 0=Bluetooth, 1=WiFi, 2=USB
    public static final String KEY_PAPER_SIZE = "paper_size";     // 0=80mm, 1=58mm

    // خيارات الطباعة (Header)
    public static final String KEY_PRINT_HEADER = "print_header";
    public static final String KEY_PRINT_LOGO = "print_logo";

    // خيارات تفاصيل المنشأة
    public static final String KEY_PRINT_COMPANY_NAME = "print_company_name";
    public static final String KEY_PRINT_ADDRESS = "print_address";
    public static final String KEY_PRINT_PHONE = "print_phone";
    public static final String KEY_PRINT_TAX_NUMBER = "print_tax_number";
    public static final String KEY_PRINT_CR_NUMBER = "print_cr_number";

    // خيارات الفوتر
    public static final String KEY_PRINT_FOOTER = "print_footer";
    public static final String KEY_INVOICE_FOOTER_MSG = "invoice_footer_msg";
    public static final String KEY_PRINT_QR = "print_qr";

    // --- النظام ---
    public static final String KEY_DEFAULT_BOX_ID = "default_box_id";

    private PrefsManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized PrefsManager getInstance(Context context) {
        if (instance == null) instance = new PrefsManager(context.getApplicationContext());
        return instance;
    }

    // دوال الحفظ والاسترجاع
    public void saveString(String key, String value) { prefs.edit().putString(key, value).apply(); }
    public String getString(String key, String def) { return prefs.getString(key, def); }
    public void saveBoolean(String key, boolean value) { prefs.edit().putBoolean(key, value).apply(); }
    public boolean getBoolean(String key, boolean def) { return prefs.getBoolean(key, def); }
    public void saveInt(String key, int value) { prefs.edit().putInt(key, value).apply(); }
    public int getInt(String key, int def) { return prefs.getInt(key, def); }
}