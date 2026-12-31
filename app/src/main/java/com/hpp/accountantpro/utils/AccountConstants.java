package com.hpp.accountantpro.utils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AccountConstants {

    // --- المستوى الأول (Root) ---
    public static final String CODE_ASSETS = "1";                  // الأصول
    public static final String CODE_LIABILITIES = "2";             // الخصوم
    public static final String CODE_EQUITY = "3";                  // حقوق الملكية
    public static final String CODE_REVENUE = "4";                 // الإيرادات
    public static final String CODE_EXPENSES = "5";                // المصروفات

    // --- حسابات الرقابة التي يُمنع التفريع اليدوي تحتها من دليل الحسابات (SAP Reconciliation Accounts) ---
    public static final String CODE_CASH_BOXES = "1101";           // النقدية بالصناديق
    public static final String CODE_BANKS = "1102";                // البنوك
    public static final String CODE_CASH_IN_TRANSIT = "110199"; // نقدية تحت التسليم (حساب وسيط)
    public static final String CODE_CUSTOMERS = "1103";            // العملاء
    public static final String CODE_SUPPLIERS = "2101";            // الموردين
    public static final String CODE_EMPLOYEES = "2103";            // ذمم ومستحقات الموظفين

    // --- الحسابات التشغيلية القياسية للمحرك المحاسبي ---
    public static final String CODE_INVENTORY = "1104";            // مخزون البضاعة
    public static final String CODE_VAT_OUTPUT = "2102";           // ضريبة القيمة المضافة - مخرجات
    public static final String CODE_CAPITAL = "3101";              // رأس المال
    public static final String CODE_OPENING_OFFSET = "3102";       // أرصدة افتتاحية / تسوية رأس المال
    public static final String CODE_SALES_REVENUE = "4101";        // إيرادات المبيعات
    public static final String CODE_SERVICE_REVENUE = "4102";      // إيرادات خدمات
    public static final String CODE_SALES_RETURNS = "4103";        // مرتجعات ومسموحات المبيعات
    public static final String CODE_SALES_DISCOUNT = "4104";       // الخصم المسموح به
    public static final String CODE_COGS = "5101";                 // تكلفة البضاعة المباعة
    public static final String CODE_INVENTORY_ADJUSTMENTS = "5102";// فروق وتسويات الجرد
    public static final String CODE_CASH_SHORTAGE = "5206";        // عجز الصندوق
    public static final String CODE_CASH_SURPLUS = "4201";         // فائض الصندوق

    private static final List<String> SYSTEM_CODES_LIST = Collections.unmodifiableList(Arrays.asList(
            CODE_ASSETS, "11", CODE_CASH_BOXES, CODE_CASH_IN_TRANSIT, CODE_BANKS, CODE_CUSTOMERS, CODE_INVENTORY, "12", "1201",
            CODE_LIABILITIES, "21", CODE_SUPPLIERS, CODE_VAT_OUTPUT, CODE_EMPLOYEES,
            CODE_EQUITY, CODE_CAPITAL, CODE_OPENING_OFFSET,
            CODE_REVENUE, CODE_SALES_REVENUE, CODE_SERVICE_REVENUE, CODE_SALES_RETURNS, CODE_SALES_DISCOUNT, CODE_CASH_SURPLUS,
            CODE_EXPENSES, CODE_COGS, CODE_INVENTORY_ADJUSTMENTS, "52", "5201", "5202", "5203", "5204", "5205", CODE_CASH_SHORTAGE,
            "310101", "310201", "410101", "410201", "410301", "410401", "420101", "510101", "510201",
            "520101", "520201", "520301", "520401", "520501", "520601",
            // حسابات فئات الأصول الثابتة والإهلاك (P2)
            "120101", "120102", "1202", "120201", "120202", "1203", "120301", "120302", "1204", "120401", "120402", "5207", "520701", "520702", "520703", "520704"
    ));

    private static final Set<String> SYSTEM_CODES_SET = Collections.unmodifiableSet(new HashSet<>(SYSTEM_CODES_LIST));

    public static List<String> getSystemAccountCodes() {
        return SYSTEM_CODES_LIST;
    }

    public static boolean isSystemCode(String code) {
        return code != null && SYSTEM_CODES_SET.contains(code.trim());
    }

    /**
     * حسابات الرقابة التي تُدار حصراً من شاشاتها المختصة (العملاء/الموردون، الموظفون، الصناديق، المخزون).
     */
    public static boolean isRestrictedControlCode(String code) {
        if (code == null) return false;
        String c = code.trim();
        return CODE_CUSTOMERS.equals(c)
                || CODE_SUPPLIERS.equals(c)
                || CODE_EMPLOYEES.equals(c)
                || CODE_CASH_BOXES.equals(c)
                || CODE_BANKS.equals(c)
                || CODE_INVENTORY.equals(c);
    }
}
