package com.hpp.accountantpro.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class CommissionMath {
    private CommissionMath() {}

    /** Null denotes an invalid rate. A net loss never creates a salary deduction. */
    public static BigDecimal estimate(double sales, double refunds, boolean net, String raw) {
        String input=NumericInputHelper.toAsciiDigits(raw).trim().replace(',','.');
        if(!input.matches("[0-9]{1,3}([.][0-9]{1,6})?")) return null;
        BigDecimal rate=new BigDecimal(input);
        if(rate.compareTo(BigDecimal.valueOf(100))>0) return null;
        BigDecimal base=BigDecimal.valueOf(sales);
        if(net) base=base.subtract(BigDecimal.valueOf(refunds));
        return base.max(BigDecimal.ZERO).multiply(rate).movePointLeft(2).setScale(2,RoundingMode.HALF_UP);
    }
}
