package com.hpp.accountantpro.data.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "document_sequences",
    indices = {
        @Index(value = {"doc_type", "employee_code", "fiscal_year"}, unique = true)
    }
)
public class DocumentSequence extends BaseEntity {

    @androidx.annotation.NonNull
    @ColumnInfo(name = "employee_code", defaultValue = "'MAN'")
    @SerializedName("employee_code")
    public String employeeCode = "MAN";


    @NonNull
    @ColumnInfo(name = "doc_type")
    @SerializedName("doc_type")
    public String docType = "";

    @ColumnInfo(name = "fiscal_year")
    @SerializedName("fiscal_year")
    public int fiscalYear;

    @ColumnInfo(name = "prefix")
    @SerializedName("prefix")
    public String prefix;

    @ColumnInfo(name = "last_number")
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

    @androidx.room.Ignore
    public DocumentSequence(@androidx.annotation.NonNull String docType,
                            @androidx.annotation.NonNull String employeeCode,
                            int fiscalYear,
                            String prefix,
                            long lastNumber) {
        super();
        this.docType = docType;
        this.employeeCode = employeeCode;
        this.fiscalYear = fiscalYear;
        this.prefix = prefix;
        this.lastNumber = lastNumber;
    }

}
