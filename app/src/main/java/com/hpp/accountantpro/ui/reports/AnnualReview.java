package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.data.models.TrialBalanceRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

final class AnnualReview {
    final int gaps;
    final long pending;
    long debit,credit,income,expenses;

    long distribution(int percent){
        if(percent<0 || percent>100)throw new IllegalArgumentException();
        long profit=Math.max(0,Math.subtractExact(income,expenses));
        return BigDecimal.valueOf(profit).multiply(BigDecimal.valueOf(percent))
                .movePointLeft(2).setScale(0,RoundingMode.HALF_UP).longValueExact();
    }

    AnnualReview withPeriod(List<TrialBalanceRow> rows){
        income=expenses=0;
        for(var row:rows){
            long net=BigDecimal.valueOf(row.totalCredit).subtract(BigDecimal.valueOf(row.totalDebit))
                    .movePointRight(2).setScale(0,RoundingMode.HALF_UP).longValueExact();
            if("REVENUE".equals(row.accountType))income=Math.addExact(income,net);
            if("EXPENSE".equals(row.accountType))expenses=Math.subtractExact(expenses,net);
        }
        return this;
    }

    AnnualReview(List<TrialBalanceRow> balances,int gaps,long pending){
        this.gaps=gaps;
        this.pending=pending;
        // Net each leaf first. Gross journal turnover is not a closing balance.
        for(var row:balances){
            long cents=BigDecimal.valueOf(row.totalDebit).subtract(BigDecimal.valueOf(row.totalCredit))
                    .movePointRight(2).setScale(0,RoundingMode.HALF_UP).longValueExact();
            if(cents>0) debit=Math.addExact(debit,cents);
            else credit=Math.subtractExact(credit,cents);
        }
    }
}
