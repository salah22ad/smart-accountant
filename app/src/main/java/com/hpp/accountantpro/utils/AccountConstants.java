package com.hpp.accountantpro.utils;

public class AccountConstants {

    // --- المستوى الأول (Root) ---
    public static final String CODE_ASSETS = "1";                  // الأصول
    public static final String CODE_LIABILITIES = "2";             // الخصوم
    public static final String CODE_EQUITY = "3";                  // حقوق الملكية
    public static final String CODE_REVENUE = "4";                 // الإيرادات
    public static final String CODE_EXPENSES = "5";                // المصروفات

    // --- الحسابات الرئيسية التي يمنع الإضافة تحتها يدوياً ---
    public static final String CODE_CASH_BOXES = "1101";           // النقدية بالصناديق
    public static final String CODE_BANKS = "1102";                // البنوك
    public static final String CODE_CUSTOMERS = "1103";            // العملاء
    public static final String CODE_SUPPLIERS = "2101";            // الموردين

    // --- الحسابات التشغيلية القياسية للمحرك المحاسبي ---
    public static final String CODE_INVENTORY = "1104";            // مخزون البضاعة
    public static final String CODE_VAT_OUTPUT = "2102";           // ضريبة القيمة المضافة - مخرجات
    public static final String CODE_CAPITAL = "3101";              // رأس المال
    public static final String CODE_SALES_REVENUE = "4101";        // إيرادات المبيعات
    public static final String CODE_SERVICE_REVENUE = "4102";      // إيرادات خدمات
    public static final String CODE_SALES_RETURNS = "4103";        // مرتجعات ومسموحات المبيعات
    public static final String CODE_SALES_DISCOUNT = "4104";       // الخصم المسموح به
    public static final String CODE_COGS = "5101";                 // تكلفة البضاعة المباعة
    public static final String CODE_INVENTORY_ADJUSTMENTS = "5102";// فروق وتسويات الجرد
    public static final String CODE_CASH_SHORTAGE = "5206";        // عجز الصندوق
    public static final String CODE_CASH_SURPLUS = "4201";         // فائض الصندوق
}
