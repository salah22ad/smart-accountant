package com.hpp.accountantpro.ui.sales;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.Serializable;

public class PaymentLeg implements Serializable {
    private static final long serialVersionUID = 2L;

    @NonNull public String boxId;
    @Nullable public String currencyId;
    public double foreignAmount;
    public double exchangeRate;
    @Nullable public String currencySymbol;
    public double localEquivalent;

    public PaymentLeg(@NonNull String boxId,
                      double foreignAmount,
                      double exchangeRate,
                      @Nullable String currencySymbol) {
        this(boxId, null, foreignAmount, exchangeRate, currencySymbol);
    }

    public PaymentLeg(@NonNull String boxId,
                      @Nullable String currencyId,
                      double foreignAmount,
                      double exchangeRate,
                      @Nullable String currencySymbol) {
        this.boxId = boxId;
        this.currencyId = (currencyId != null && !currencyId.trim().isEmpty()) ? currencyId.trim() : null;
        this.foreignAmount = foreignAmount;
        this.exchangeRate = (Double.isFinite(exchangeRate) && exchangeRate > 0.0) ? exchangeRate : 1.0;
        this.currencySymbol = currencySymbol;
        this.localEquivalent = Math.round(foreignAmount * this.exchangeRate * 100.0) / 100.0;
    }
}
