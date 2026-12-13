package com.hpp.accountantpro.data.models;

import androidx.room.ColumnInfo;
import com.google.gson.annotations.SerializedName;

public class LedgerLineItem {
    @ColumnInfo(name = "entry_id")
    @SerializedName("entry_id")
    public String entryId;

    @ColumnInfo(name = "entry_number")
    @SerializedName("entry_number")
    public String entryNumber;

    @ColumnInfo(name = "entry_date")
    @SerializedName("entry_date")
    public long entryDate;

    @ColumnInfo(name = "reference_type")
    @SerializedName("reference_type")
    public String referenceType;

    @ColumnInfo(name = "reference_id")
    @SerializedName("reference_id")
    public String referenceId;

    @ColumnInfo(name = "entry_description")
    @SerializedName("entry_description")
    public String entryDescription;

    @ColumnInfo(name = "line_description")
    @SerializedName("line_description")
    public String lineDescription;

    @ColumnInfo(name = "status")
    @SerializedName("status")
    public String status;

    @ColumnInfo(name = "debit")
    @SerializedName("debit")
    public double debit;

    @ColumnInfo(name = "credit")
    @SerializedName("credit")
    public double credit;

    @ColumnInfo(name = "account_id")
    @SerializedName("account_id")
    public String accountId;

    public LedgerLineItem() {}
}
