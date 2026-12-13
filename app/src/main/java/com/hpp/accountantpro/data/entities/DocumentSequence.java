package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "document_sequences",
    indices = {
        @Index(value = {"doc_type", "fiscal_year"}, unique = true)
    }
)
public class DocumentSequence extends BaseEntity {

    @NonNull
    @ColumnInfo(name = "doc_type")
    @PropertyName("doc_type")
    @SerializedName("doc_type")
    public String docType = "";

    @ColumnInfo(name = "fiscal_year")
    @PropertyName("fiscal_year")
    @SerializedName("fiscal_year")
    public int fiscalYear;

    @ColumnInfo(name = "prefix")
    @PropertyName("prefix")
    @SerializedName("prefix")
    public String prefix;

    @ColumnInfo(name = "last_number")
    @PropertyName("last_number")
    @SerializedName("last_number")
    public long lastNumber;

    public DocumentSequence() {
        super();
    }

    @Ignore
    public DocumentSequence(@NonNull String docType, int fiscalYear, String prefix, long lastNumber) {
        super();
        this.docType = docType;
        this.fiscalYear = fiscalYear;
        this.prefix = prefix;
        this.lastNumber = lastNumber;
    }
}
