package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class PrefsManager {
    private final SharedPreferences pref;
    private final SharedPreferences.Editor editor;

    // --- مفاتيح هوية المنشأة ---
    public static final String KEY_SHOP_NAME_AR = "shop_name_ar";
    public static final String KEY_SHOP_NAME_EN = "shop_name_en";
    public static final String KEY_ADDRESS = "address";
    public static final String KEY_MOBILE = "mobile";
    public static final String KEY_TAX_NUMBER = "tax_number";
    public static final String KEY_LOGO_PATH = "logo_path";
    public static final String KEY_STAMP_PATH = "stamp_path";
    public static final String KEY_SIGNATURE_PATH = "signature_path";

    // --- مفاتيح إعدادات الفواتير والمخزون ---
    public static final String KEY_ALLOW_RETURN_NO_INVOICE = "allow_return_no_invoice";
    public static final String KEY_SHOW_CURRENT_BALANCE = "show_current_balance";
    public static final String KEY_PREVENT_SELL_BELOW_COST = "prevent_sell_below_cost";
    public static final String KEY_SHOW_MOBILE_IN_INVOICE = "show_mobile_in_invoice";
    public static final String KEY_AUTO_POST_CASH = "auto_post_cash";
    public static final String KEY_SHOW_COST_IN_INVOICE = "show_cost_in_invoice"; 
    public static final String KEY_CHECK_BOX_BALANCE = "check_box_balance";
    public static final String KEY_ALLOW_NEGATIVE_STOCK = "allow_negative_stock";

    // --- مفاتيح إعدادات الطباعة ---
    public static final String KEY_PRINT_HEADER_NAME = "print_header_name";
    public static final String KEY_PRINT_HEADER_ADDRESS = "print_header_address";
    public static final String KEY_PRINT_HEADER_PHONE = "print_header_phone";
    public static final String KEY_DEFAULT_BOX_ID = "default_box_id";
    public static final String KEY_REPEAT_HEADER = "repeat_header";
    public static final String KEY_PRINT_DATE = "print_date";
    public static final String KEY_PRINT_TIME = "print_time";
    public static final String KEY_TAFQEET = "tafqeet"; 
    public static final String KEY_SHOW_STAMP_ON_VOUCHER = "show_stamp_voucher";
    public static final String KEY_SHOW_STAMP_ON_INVOICE = "show_stamp_invoice";
    public static final String KEY_SHOW_STAMP_ON_STATEMENT = "show_stamp_statement";
    public static final String KEY_PAPER_SIZE = "paper_size"; // A4, 80mm

    // --- إعدادات المزامنة والسيرفر ---
    public static final String KEY_LOCAL_SERVER_IP = "local_server_ip";
    public static final String KEY_ENABLE_CLOUD_SYNC = "enable_cloud_sync";
    public static final String KEY_ENABLE_LOCAL_SYNC = "enable_local_sync";

    public PrefsManager(Context context) {
        pref = context.getSharedPreferences("AccountantProConfig", Context.MODE_PRIVATE);
        editor = pref.edit();
    }

    public void setBoolean(String key, boolean value) { editor.putBoolean(key, value).apply(); }
    public boolean getBoolean(String key, boolean defValue) { return pref.getBoolean(key, defValue); }

    public void setString(String key, String value) { editor.putString(key, value).apply(); }
    public String getString(String key) { return pref.getString(key, ""); }
    
    public void setInt(String key, int value) { editor.putInt(key, value).apply(); }
    public int getInt(String key, int defValue) { return pref.getInt(key, defValue); }
    
    public void clear() { editor.clear().apply(); }
}