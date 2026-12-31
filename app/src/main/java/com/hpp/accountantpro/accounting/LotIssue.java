package com.hpp.accountantpro.accounting;

import java.util.List;

/** Physical picking only. All parts retain the invoice's weighted average cost. */
public final class LotIssue {
    public String code;
    public String expiry;
    public double available;

    interface Writer {
        void save(String code, String expiry, double quantity, double balance);
    }

    static void issue(List<LotIssue> sorted, double quantity, double finalBalance, Writer writer) {
        double remaining = quantity;
        for (LotIssue lot : sorted) {
            if (remaining <= 0) break;
            if (!(lot.available > 0)) continue;
            double take = Math.min(remaining, lot.available);
            remaining -= take;
            if (remaining < 1e-10 && remaining < take * 1e-9) {
                take += remaining;
                remaining = 0;
            }
            writer.save(lot.code, lot.expiry, take, finalBalance + remaining);
        }
        // Old stock and untracked receipts must never acquire a fictional batch.
        if (remaining > 0) writer.save(null, null, remaining, finalBalance);
    }
}
