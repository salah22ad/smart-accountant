package com.hpp.accountantpro.data.models;

import androidx.room.ColumnInfo;
import com.google.gson.annotations.SerializedName;

public class TrialBalanceRow {
    @ColumnInfo(name = "account_id")
    @SerializedName("account_id")
    public String accountId;

    @ColumnInfo(name = "account_code")
    @SerializedName("account_code")
    public String accountCode;

    @ColumnInfo(name = "account_name")
    @SerializedName("account_name")
    public String accountName;

    @ColumnInfo(name = "account_type")
    @SerializedName("account_type")
    public String accountType;

    @ColumnInfo(name = "account_nature")
    @SerializedName("account_nature")
    public String accountNature;

    @ColumnInfo(name = "total_debit")
    @SerializedName("total_debit")
    public double totalDebit;

    @ColumnInfo(name = "total_credit")
    @SerializedName("total_credit")
    public double totalCredit;

    @ColumnInfo(name = "current_balance")
    @SerializedName("current_balance")
    public double currentBalance;

    public TrialBalanceRow() {}

    // Statements aggregate by section. A debit sales return reduces revenue.
    public double getStatementBalance() {
        if ("REVENUE".equals(accountType) || "LIABILITY".equals(accountType) || "EQUITY".equals(accountType))
            return totalCredit-totalDebit;
        if ("ASSET".equals(accountType) || "EXPENSE".equals(accountType))
            return totalDebit-totalCredit;
        return getNetBalance();
    }

    public double getNetBalance() {
        return "CREDIT".equals(accountNature)
                ? (totalCredit - totalDebit)
                : (totalDebit - totalCredit);
    }
}
