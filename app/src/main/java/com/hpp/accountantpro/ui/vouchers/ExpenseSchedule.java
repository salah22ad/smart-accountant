package com.hpp.accountantpro.ui.vouchers;

import java.time.LocalDate;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

@androidx.annotation.Keep
final class ExpenseSchedule {
    String id,first,category,account,box,currency,note;
    String occurrenceId;
    boolean cloud,ready,waiting;
    int interval,index;
    double amount;

    LocalDate due(){
        LocalDate start=LocalDate.parse(first);
        switch(interval){
            case 0:return start.plusWeeks(index);
            case 1:return start.plusMonths(index);
            case 2:return start.plusYears(index);
            default:throw new IllegalArgumentException();
        }
    }
    String occurrence(){
        if(cloud)return occurrenceId;
        return UUID.nameUUIDFromBytes((id+"|"+due()).getBytes(StandardCharsets.UTF_8)).toString();
    }
}
