package com.hpp.accountantpro.accounting;

import java.util.List;

/** Physical picking only. All parts retain the invoice's weighted average cost. */
public final class LotIssue {
    public String code;
    public String expiry;
    public double available;

    // A linked return can inherit a physical lot only when every source row agrees.
    static LotIssue source(List<com.hpp.accountantpro.data.entities.StockMovement> movements,
                           String product, String store, String kind) {
        LotIssue result = null;
        for (var row : movements) {
            if (!product.equals(row.productId) || !kind.equals(row.movementType)) continue;
            if (!store.equals(row.storeId) || row.lotCode == null || row.lotExpiry == null
                    || row.lotCode.isEmpty() || row.lotExpiry.isEmpty()) return null;
            if (result != null && (!result.code.equals(row.lotCode)
                    || !result.expiry.equals(row.lotExpiry))) return null;
            result = new LotIssue();
            result.code = row.lotCode;
            result.expiry = row.lotExpiry;
        }
        return result;
    }

    // A full return has a unique allocation even if the original issue spanned several lots.
    static List<LotIssue> fullReturn(List<com.hpp.accountantpro.data.entities.StockMovement> original,
            List<com.hpp.accountantpro.data.entities.StockMovement> returned,String product,String store,
            String kind,double quantity){
        var groups=new java.util.LinkedHashMap<List<String>,LotIssue>();
        boolean sale="SALE".equals(kind);
        for(var row:original){
            if(!product.equals(row.productId)||!kind.equals(row.movementType))continue;
            if(!store.equals(row.storeId)||row.lotCode==null||row.lotCode.isEmpty()||
                    row.lotExpiry==null||row.lotExpiry.isEmpty())return java.util.Collections.emptyList();
            var lot=groups.computeIfAbsent(java.util.Arrays.asList(row.lotCode,row.lotExpiry),k->new LotIssue());
            lot.code=row.lotCode;
            lot.expiry=row.lotExpiry;
            lot.available+=sale?row.quantityOut:row.quantityIn;
        }
        for(var row:returned){
            var lot=groups.get(java.util.Arrays.asList(row.lotCode,row.lotExpiry));
            if(lot==null||!store.equals(row.storeId))return java.util.Collections.emptyList();
            lot.available-=sale?row.quantityIn:row.quantityOut;
            if(lot.available < -1e-7)return java.util.Collections.emptyList();
        }
        var parts=new java.util.ArrayList<LotIssue>();
        double total=0;
        for(var lot:groups.values())if(lot.available>1e-7){
            parts.add(lot);
            total+=lot.available;
        }
        return Math.abs(quantity-total)<1e-7?parts:java.util.Collections.emptyList();
    }

    static boolean canIssue(double stock, double requested, double valid, double expired, boolean legacyExpired) {
        if (!legacyExpired && expired <= 0) return true;
        double usable = Math.max(0, stock - expired);
        if (legacyExpired) usable = Math.min(usable, valid);
        return requested <= usable + 0.0000001;
    }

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
