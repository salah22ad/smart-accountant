package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.data.models.TrialBalanceRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

final class AnnualReview {
    final int gaps;
    final long pending;
    long debit,credit;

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
