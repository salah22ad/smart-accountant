package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "journal_entry_lines",
    foreignKeys = {
        @ForeignKey(entity = JournalEntry.class, parentColumns = "id", childColumns = "journal_entry_id", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "account_id", onDelete = ForeignKey.RESTRICT)
    },
    indices = {
        @Index(value = "journal_entry_id"),
        @Index(value = "account_id"),
        @Index(value = "partner_id")
    }
)
public class JournalEntryLine extends BaseEntity {

    @NonNull
    @ColumnInfo(name = "journal_entry_id")
    @PropertyName("journal_entry_id")
    @SerializedName("journal_entry_id")
    public String journalEntryId = "";

    @NonNull
    @ColumnInfo(name = "account_id")
    @PropertyName("account_id")
    @SerializedName("account_id")
    public String accountId = "";

    @ColumnInfo(name = "partner_id")
    @PropertyName("partner_id")
    @SerializedName("partner_id")
    public String partnerId;

    @ColumnInfo(name = "description")
    @PropertyName("description")
    @SerializedName("description")
    public String description;

    @ColumnInfo(name = "debit")
    @PropertyName("debit")
    @SerializedName("debit")
    public double debit;

    @ColumnInfo(name = "credit")
    @PropertyName("credit")
    @SerializedName("credit")
    public double credit;

    @ColumnInfo(name = "currency_id")
    @PropertyName("currency_id")
    @SerializedName("currency_id")
    public String currencyId;

    @ColumnInfo(name = "exchange_rate")
    @PropertyName("exchange_rate")
    @SerializedName("exchange_rate")
    public double exchangeRate = 1.0;

    @ColumnInfo(name = "foreign_amount")
    @PropertyName("foreign_amount")
    @SerializedName("foreign_amount")
    public double foreignAmount;

    @ColumnInfo(name = "line_order")
    @PropertyName("line_order")
    @SerializedName("line_order")
    public int lineOrder;

    public JournalEntryLine() {
        super();
    }

    @Ignore
    public JournalEntryLine(@NonNull String accountId, String partnerId, String description, double debit, double credit) {
        super();
        this.accountId = accountId;
        this.partnerId = partnerId;
        this.description = description;
        this.debit = debit;
        this.credit = credit;
        this.exchangeRate = 1.0;
    }
}
