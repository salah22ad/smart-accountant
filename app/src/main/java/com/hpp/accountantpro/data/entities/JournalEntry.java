package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "journal_entries",
    indices = {
        @Index(value = {"reference_type","reference_id"}),
        @Index(value = "entry_number", unique = true),
        @Index(value = "entry_date"),
        @Index(value = "reference_id")
    }
)
public class JournalEntry extends BaseEntity {

    @ColumnInfo(name = "entry_number")
    @SerializedName("entry_number")
    public String entryNumber;

    @ColumnInfo(name = "entry_date")
    @SerializedName("entry_date")
    public long entryDate;

    @ColumnInfo(name = "reference_type")
    @SerializedName("reference_type")
    public String referenceType; // SALES, PURCHASE, SALES_RETURN, PURCHASE_RETURN, RECEIPT, PAYMENT, OPENING, ADJUSTMENT, REVERSAL, MANUAL

    @ColumnInfo(name = "reference_id")
    @SerializedName("reference_id")
    public String referenceId;

    @ColumnInfo(name = "description")
    @SerializedName("description")
    public String description;

    @ColumnInfo(name = "total_debit")
    @SerializedName("total_debit")
    public double totalDebit;

    @ColumnInfo(name = "total_credit")
    @SerializedName("total_credit")
    public double totalCredit;

    @ColumnInfo(name = "status")
    @SerializedName("status")
    public String status; // POSTED, REVERSED

    @ColumnInfo(name = "reversed_by_entry_id")
    @SerializedName("reversed_by_entry_id")
    public String reversedByEntryId;

    @ColumnInfo(name = "user_id")
    @SerializedName("user_id")
    public String userId;

    @ColumnInfo(name = "fiscal_year")
    @SerializedName("fiscal_year")
    public int fiscalYear;

    public JournalEntry() {
        super();
        this.entryDate = System.currentTimeMillis();
        this.status = "POSTED";
    }
}
