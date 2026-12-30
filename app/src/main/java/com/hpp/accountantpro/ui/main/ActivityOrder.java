package com.hpp.accountantpro.ui.main;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Only reorders cards already supplied for this session. */
enum ActivityOrder {
    GROCERY("sales,top,inventory,cash"),
    PHARMACY("inventory,stockValue,purchases,top"),
    ELECTRONICS("stockValue,profit,receivable,sales"),
    CLOTHING("top,stockValue,sales,profit"),
    CONTRACTING("expenses,payable,receivable,cash"),
    SERVICES("profit,receivable,expenses,cash"),
    WHOLESALE("receivable,payable,staff,stockValue"),
    RESTAURANT("orders,sales,top,expenses");

    final String priority;
    ActivityOrder(String priority) { this.priority=priority; }

    static <T> void apply(List<T> cards, Function<T,String> id, String priority) {
        List<String> keys=Arrays.asList(priority.split(","));
        cards.sort(Comparator.comparingInt(card -> {
            int rank=keys.indexOf(id.apply(card));
            return rank<0 ? Integer.MAX_VALUE : rank;
        }));
    }
}
