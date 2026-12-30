package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * مدير التفضيلات الموحد لتطبيق المحاسب الذكي.
 * يوحّد مفاتيح المنشأة والفواتير والطباعة والمزامنة في ملف واحد.
 */
public class PrefsManager {
    public static final String KEY_PDF_PAPER_SIZE = "pdf_paper_size";

    public String getPdfPaperSize() {
        String val = getString(KEY_PDF_PAPER_SIZE, "A4");
        return ("A5".equalsIgnoreCase(val)) ? "A5" : "A4";
    }

    public void setPdfPaperSize(String size) {
        String clean = ("A5".equalsIgnoreCase(size)) ? "A5" : "A4";
        saveString(KEY_PDF_PAPER_SIZE, clean);
    }

    private static final String PREF_NAME = "AccountantProPrefs";
    private static volatile PrefsManager instance;

    private final SharedPreferences pref;
    private final SharedPreferences.Editor editor;

    // --- مفاتيح هوية المنشأة ---
    public static final String KEY_SHOP_NAME_AR = "shop_name_ar";
    public static final String KEY_CURRENCY_SUBUNIT = "currency_subunit";
    public static final String KEY_SHOP_NAME_EN = "shop_name_en";
    public static final String KEY_ADDRESS = "shop_address";
    public static final String KEY_PHONE = "shop_phone";
    public static final String KEY_MOBILE = KEY_PHONE;
    public static final String KEY_TAX_NUMBER = "tax_number";
    public static final String KEY_CR_NUMBER = "cr_number";
    public static final String KEY_LOGO_PATH = "shop_logo_path";
    public static final String KEY_STAMP_PATH = "shop_stamp_path";
    public static final String KEY_SIGNATURE_PATH = "shop_signature_path";

    // --- مفاتيح إعدادات الفواتير والمخزون ---
    public static final String KEY_ALLOW_RETURN_NO_INVOICE = "allow_return_no_invoice";
    public static final String KEY_SHOW_CURRENT_BALANCE = "show_current_balance";
    public static final String KEY_PREVENT_SELL_BELOW_COST = "prevent_sell_below_cost";
    public static final String KEY_SHOW_MOBILE_IN_INVOICE = "show_mobile_in_invoice";
    public static final String KEY_AUTO_POST_CASH = "auto_post_cash";
    public static final String KEY_SHOW_COST_IN_INVOICE = "show_cost_in_invoice";
    public static final String KEY_CHECK_BOX_BALANCE = "check_box_balance";
    public static final String KEY_ALLOW_NEGATIVE_STOCK = "allow_negative_stock";
    public static final String LAST_PRODUCT_PRICE = "last_product_price";
    public static final String PURCHASE_EXPIRY = "purchase_expiry_prompt";
    public static final String LIST_FIRST = "wholesale_before_history";
    public static final String LAST_CUSTOMER_PRICE = "last_customer_price";

    // --- مفاتيح إعدادات الطباعة ---
    public static final String KEY_PRINTER_TYPE = "printer_type"; // 0=Bluetooth, 1=WiFi, 2=USB
    public static final String KEY_PAPER_SIZE = "paper_size";     // 0=80mm, 1=58mm
    public static final String KEY_PRINT_HEADER = "print_header";
    public static final String KEY_THERMAL_PREVIEW = "thermal_preview";
    public static final String KEY_PRINT_LOGO = "print_logo";
    public static final String KEY_PRINT_COMPANY_NAME = "print_company_name";
    public static final String KEY_PRINT_HEADER_NAME = KEY_PRINT_COMPANY_NAME;
    public static final String KEY_PRINT_ADDRESS = "print_address";
    public static final String KEY_PRINT_HEADER_ADDRESS = KEY_PRINT_ADDRESS;
    public static final String KEY_PRINT_PHONE = "print_phone";
    public static final String KEY_PRINT_HEADER_PHONE = KEY_PRINT_PHONE;
    public static final String KEY_PRINT_TAX_NUMBER = "print_tax_number";
    public static final String KEY_PRINT_CR_NUMBER = "print_cr_number";
    public static final String KEY_PRINT_FOOTER = "print_footer";
    public static final String KEY_INVOICE_FOOTER_MSG = "invoice_footer_msg";
    public static final String KEY_PRINT_QR = "print_qr";
    public static final String KEY_REPEAT_HEADER = "repeat_header";
    public static final String KEY_PRINT_DATE = "print_date";
    public static final String KEY_PRINT_TIME = "print_time";
    public static final String KEY_TAFQEET = "tafqeet";
    public static final String KEY_SHOW_STAMP_ON_VOUCHER = "show_stamp_voucher";
    public static final String KEY_SHOW_STAMP_ON_INVOICE = "show_stamp_invoice";
    public static final String KEY_SHOW_STAMP_ON_STATEMENT = "show_stamp_statement";

    // --- مفاتيح النظام والمزامنة ---
    public static final String KEY_DEFAULT_BOX_ID = "default_box_id";
    public static final String KEY_APP_LANGUAGE = "app_language"; // system, ar, en
    public static final String KEY_THEME_MODE = "theme_mode";     // 0=System, 1=Light, 2=Dark
    public static final String KEY_PRIVACY_MODE = "privacy_mode";
    public static final String KEY_EXPERIENCE_MODE = "experience_mode"; // 0=Simple, 1=Advanced
    public static final String KEY_LOCAL_SERVER_IP = "local_server_ip";
    public static final String KEY_ENABLE_CLOUD_SYNC = "enable_cloud_sync";
    public static final String KEY_ENABLE_LOCAL_SYNC = "enable_local_sync";

    // --- مفاتيح التهيئة والدخول والعملة ---
    public static final String KEY_ONBOARDING_DONE = "onboarding_done";
    public static final String KEY_TOUR_DONE = "tour_done";
    public static final String KEY_IS_DEMO_MODE = "is_demo_mode";
    // ===== Usage Limit Guards (Phase 1) =====
    public static final String KEY_COMPANY_OPS_COUNT = "company_ops_count";
    public static final String KEY_COMPANY_OPS_SYNCED_AT = "company_ops_synced_at";
    public static final String KEY_PLAN_TYPE = "plan_type";  // FREE, PRO
    public static final String KEY_EMPLOYEE_COUNT_BY_ROLE = "employee_count_by_role";  // JSON: {"CASHIER":1,"ACCOUNTANT":0,...}
    public static final String KEY_LOCAL_OPS_COUNT = "local_ops_count_cache";
    
    public static final String KEY_AUTH_TYPE = "auth_type"; // GUEST, EMAIL, GOOGLE, EMPLOYEE
    public static final String KEY_AUTH_EMAIL = "auth_email";
    public static final String KEY_CURRENCY_NAME = "currency_name";
    public static final String KEY_CURRENCY_CODE = "currency_code";
    public static final String KEY_CURRENCY_SYMBOL = "currency_symbol";
    public static final String KEY_BUSINESS_TEMPLATE = "business_template";
    public static final String KEY_GMS_AVAILABLE = "gms_available";
    public static final String KEY_DEVICE_ID = "device_id";
    public static final String KEY_DEVICE_CREATED_AT = "device_created_at";
    public static final String KEY_CLOUD_UID = "cloud_uid";
    public static final String KEY_GUEST_UID = "guest_uid";
    public static final String KEY_ACTIVE_COMPANY_ID = "active_company_id";
    public static final String KEY_DEFAULT_BRANCH_ID = "default_branch_id";
    public static final String KEY_DEFAULT_WAREHOUSE_ID = "default_warehouse_id";
    public static final String KEY_PENDING_NEW_USER = "pending_new_user";
    public static final String KEY_PENDING_NEW_USER_NAME = "pending_new_user_name";
    public static final String KEY_PENDING_NEW_USER_EMAIL = "pending_new_user_email";
    public static final String KEY_PENDING_NEW_USER_PROVIDER = "pending_new_user_provider";
    public static final String KEY_PENDING_CURRENCY_SETUP = "pending_currency_setup";
    public static final String KEY_LAST_SHIFT_CLOSE_TIME = "last_shift_close_time";
    // P1-7: وقت آخر إغلاق وردية لكل صندوق + P1-10: هوية الطابعة
    public static final String KEY_LAST_SHIFT_CLOSE_BOX_PREFIX = "last_shift_close_";
    public static final String KEY_PRINTER_MAC = "printer_mac_address";
    public static final String KEY_PRINTER_WIFI_IP = "printer_wifi_ip";
    public static final String KEY_CUSTOM_UNITS_JSON = "custom_units_json";
    public static final String KEY_CUSTOM_CATEGORIES_JSON = "custom_categories_json";
    public static final String KEY_MAX_DEVICES = "max_devices";
    public static final String KEY_ACTIVE_MEMBER_ID = "active_member_id";
    public static final String KEY_LOGO_HASH = "logo_hash";
    public static final String KEY_STAMP_HASH = "stamp_hash";
    public static final String KEY_SIGNATURE_HASH = "signature_hash";
    public static final String KEY_SYNC_CURSOR_MS = "sync_cursor_ms";
    public static final String KEY_LAST_SYNC_TIME = "last_sync_time";
    public static final String KEY_LAST_BEACON_SIG = "last_beacon_sig";
    public static final String KEY_LAST_SYNC_COMPANY_ID = "last_sync_company_id";
    public static final String KEY_LAST_SYNC_MEMBER_ID = "last_sync_member_id";
    public static final String KEY_LAST_SYNC_SCOPE_SIG = "last_sync_scope_sig";

    public PrefsManager(Context context) {
        pref = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = pref.edit();
    }

    public static PrefsManager getInstance(Context context) {
        if (instance == null) {
            synchronized (PrefsManager.class) {
                if (instance == null) {
                    instance = new PrefsManager(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    // String
    public void saveString(String key, String value) { editor.putString(key, value).apply(); }
    public void setString(String key, String value) { saveString(key, value); }
    public String getString(String key, String defValue) { return pref.getString(key, defValue); }
    public String getString(String key) { return pref.getString(key, ""); }

    // Boolean
    public void saveBoolean(String key, boolean value) { editor.putBoolean(key, value).apply(); }
    public void setBoolean(String key, boolean value) { saveBoolean(key, value); }
    public boolean getBoolean(String key, boolean defValue) { return pref.getBoolean(key, defValue); }

    // Int
    public void saveInt(String key, int value) { editor.putInt(key, value).apply(); }
    public void setInt(String key, int value) { saveInt(key, value); }
    public int getInt(String key, int defValue) { return pref.getInt(key, defValue); }

    // Long
    public void saveLong(String key, long value) { editor.putLong(key, value).apply(); }
    public long getLong(String key, long defValue) { return pref.getLong(key, defValue); }

    public void remove(String key) { editor.remove(key).apply(); }
    public void clearKeysWithPrefix(String prefix) {
        for (String k : new java.util.ArrayList<>(pref.getAll().keySet())) {
            if (k != null && k.startsWith(prefix)) {
                editor.remove(k);
            }
        }
        editor.apply();
    }


    // --- تصميم التقارير PDF الجديد ---
    public static final String KEY_PDF_NEW_DESIGN = "pdf_new_design";
    public static final String KEY_PDF_IDENTITY_COLOR = "pdf_identity_color";
}
