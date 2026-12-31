package com.hpp.accountantpro.utils;

public final class ForecastTotals {
    public final long cash;
    private final int horizon;
    public long receipts,payments;
    private final long[] incoming,outgoing;

    public long incoming(int day){return incoming[day];}
    public long outgoing(int day){return outgoing[day];}
    public long[] closingBalances(){
        long[] balances=new long[horizon+1];
        long balance=cash;
        for(int i=0;i<=horizon;i++){
            balance=Math.subtractExact(Math.addExact(balance,incoming[i]),outgoing[i]);
            balances[i]=balance;
        }
        return balances;
    }

    public ForecastTotals(long cash,int horizon){
        this.cash=cash;
        this.horizon=horizon;
        incoming=new long[horizon+1];
        outgoing=new long[horizon+1];
    }

    public boolean include(DebtAging.Part part,boolean supplier){
        if(part.due<=0 || part.days>0 || part.days < -horizon) return false;
        long[] daily=supplier?outgoing:incoming;
        daily[-part.days]=Math.addExact(daily[-part.days],part.cents);
        if(supplier) payments=Math.addExact(payments,part.cents);
        else receipts=Math.addExact(receipts,part.cents);
        return true;
    }

    // Round cumulative receipts so changing the number of days cannot lose cents.
    public ForecastTotals scenario(int percent){
        if(percent<0 || percent>100)throw new IllegalArgumentException();
        var result=new ForecastTotals(cash,horizon);
        result.payments=payments;
        result.planned=planned;
        long cumulative=0;
        for(int i=0;i<=horizon;i++){
            result.outgoing[i]=outgoing[i];
            cumulative=Math.addExact(cumulative,incoming[i]);
            long rounded=java.math.BigDecimal.valueOf(cumulative).multiply(java.math.BigDecimal.valueOf(percent,2))
                    .setScale(0,java.math.RoundingMode.HALF_UP).longValueExact();
            result.incoming[i]=Math.subtractExact(rounded,result.receipts);
            result.receipts=rounded;
        }
        return result;
    }

    public long planned;
    public java.util.List<java.time.LocalDate> monthly(java.time.LocalDate today,int day,long cents){
        if(day<1 || day>31 || cents<=0)throw new IllegalArgumentException();
        var dates=new java.util.ArrayList<java.time.LocalDate>();
        var end=today.plusDays(horizon);
        for(var month=java.time.YearMonth.from(today);!month.atDay(1).isAfter(end);month=month.plusMonths(1)){
            var due=month.atDay(Math.min(day,month.lengthOfMonth()));
            if(due.isBefore(today) || due.isAfter(end))continue;
            int index=(int)(due.toEpochDay()-today.toEpochDay());
            outgoing[index]=Math.addExact(outgoing[index],cents);
            payments=Math.addExact(payments,cents);
            planned=Math.addExact(planned,cents);
            dates.add(due);
        }
        return dates;
    }

    public long projected(){return Math.subtractExact(Math.addExact(cash,receipts),payments);}
}
