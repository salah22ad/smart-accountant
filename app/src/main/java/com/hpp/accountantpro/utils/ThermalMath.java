package com.hpp.accountantpro.utils;

final class ThermalMath {
    // Debit is positive. Invert supplier invoices and customer returns.
    static double movement(String type,double net,double paid) {
        double delta=net-paid;
        return "PURCHASE".equals(type)||"SALES_RETURN".equals(type) ? -delta : delta;
    }

    static int columnStart(int width,int start,int end,boolean rtl) {
        return 8+(rtl?width-16-end:start);
    }
}
