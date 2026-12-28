package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;

public final class MerchantReports {
    private MerchantReports() {}
    public static int[] labels(String type) {
        switch (type) {
            case "SALES_SUMMARY": return new int[]{R.string.easy_sales, R.string.easy_sales_item_desc};
            case "CASHFLOW_IN_OUT": return new int[]{R.string.easy_flow, R.string.fr_report_cf_desc};
            case "EXPENSES_SUMMARY": type = "EXPENSES"; break;
            case "INVENTORY_VALUATION": type = "STOCK_VALUATION"; break;
        }
        switch (type) {
            case "INCOME_STATEMENT": return new int[]{R.string.easy_income_statement, R.string.easy_income_statement_desc};
            case "OPEN_STATEMENT": return new int[]{R.string.easy_open_statement, R.string.easy_open_statement_desc};
            case "EXPENSES": return new int[]{R.string.easy_expenses, R.string.easy_expenses_desc};
            case "PRODUCT_PROFIT": return new int[]{R.string.easy_product_profit, R.string.easy_product_profit_desc};
            case "SALES_CUSTOMER": return new int[]{R.string.easy_sales_customer, R.string.easy_sales_customer_desc};
            case "SALES_ITEM": return new int[]{R.string.easy_sales_item, R.string.easy_sales_item_desc};
            case "PURCHASE_SUPPLIER": return new int[]{R.string.easy_purchase_supplier, R.string.easy_purchase_supplier_desc};
            case "PURCHASE_ITEM": return new int[]{R.string.easy_purchase_item, R.string.easy_purchase_item_desc};
            case "STOCK_VALUATION": return new int[]{R.string.easy_stock_valuation, R.string.easy_stock_valuation_desc};
            case "STOCK_LOW": return new int[]{R.string.easy_stock_low, R.string.easy_stock_low_desc};
            default: return null;
        }
    }
}
