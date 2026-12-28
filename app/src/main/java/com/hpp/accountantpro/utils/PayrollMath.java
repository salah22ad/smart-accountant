package com.hpp.accountantpro.utils;

import java.math.BigDecimal;

public final class PayrollMath {
    private PayrollMath() {}

    public static long cents(String raw) {
        String s=NumericInputHelper.toAsciiDigits(raw).trim().replace(',','.');
        if(s.isEmpty()) return 0;
        if(!s.matches("[0-9]{1,12}([.][0-9]{1,2})?")) throw new IllegalArgumentException();
        long value=new BigDecimal(s).movePointRight(2).longValueExact();
        if(value>10_000_000_000_000L) throw new IllegalArgumentException();
        return value;
    }

    public static long[] totals(long salary,long allowance,long bonus,long commission,
                                long deduction,long advance,long shortage) {
        long expense=salary+allowance+bonus+commission-deduction;
        long net=expense-advance-shortage;
        if(expense<=0 || net<0) throw new IllegalArgumentException();
        return new long[]{expense,net};
    }
}
