package com.hpp.accountantpro.accounting;

final class ReturnMath {
    static boolean valid(double qty, double price, double total, double factor) {
        return qty > 0 && price >= 0 && factor > 0 && Double.isFinite(qty * factor)
                && Double.isFinite(qty * price) && Double.isFinite(total)
                && total >= 0 && Math.abs(Math.round(qty * price * 100) / 100d - total) < 0.00001;
    }

    static double incomingCost(double stock, double cost, double qty, double returnedCost) {
        if (stock <= 0) return returnedCost;
        return Math.round((stock * cost + qty * returnedCost) / (stock + qty) * 10000) / 10000d;
    }
}
