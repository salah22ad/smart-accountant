package com.hpp.accountantpro.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ReorderMath {
    private ReorderMath() {}

    public static long quantity(double sold,double stock,int lead){
        if(lead<1 || lead>365 || sold<=0) throw new IllegalArgumentException();
        BigDecimal thirty=BigDecimal.valueOf(30);
        return BigDecimal.valueOf(sold).multiply(BigDecimal.valueOf(lead+7))
                .subtract(BigDecimal.valueOf(stock).multiply(thirty)).max(BigDecimal.ZERO)
                .divide(thirty,0,RoundingMode.CEILING).longValueExact();
    }
}
