package com.hpp.accountantpro.data.entities;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.google.firebase.database.PropertyName;
import com.google.gson.annotations.SerializedName;

@Entity(
    tableName = "employees",
    foreignKeys = @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "account_id"),
    indices = {@Index("phone"), @Index("account_id")}
)
public class Employee extends BaseEntity {

    @ColumnInfo(name = "full_name")
    @PropertyName("full_name")
    @SerializedName("full_name")
    public String fullName;

    @ColumnInfo(name = "phone")
    @PropertyName("phone")
    @SerializedName("phone")
    public String phone;

    @ColumnInfo(name = "email")
    @PropertyName("email")
    @SerializedName("email")
    public String email;

    @ColumnInfo(name = "job_title")
    @PropertyName("job_title")
    @SerializedName("job_title")
    public String jobTitle;

    @ColumnInfo(name = "job_description")
    @PropertyName("job_description")
    @SerializedName("job_description")
    public String jobDescription;

    @ColumnInfo(name = "base_salary")
    @PropertyName("base_salary")
    @SerializedName("base_salary")
    public double baseSalary;

    @ColumnInfo(name = "hire_date")
    @PropertyName("hire_date")
    @SerializedName("hire_date")
    public long hireDate;

    @ColumnInfo(name = "account_id")
    @PropertyName("account_id")
    @SerializedName("account_id")
    public String accountId;

    @ColumnInfo(name = "current_balance")
    @PropertyName("current_balance")
    @SerializedName("current_balance")
    public double currentBalance;

    @ColumnInfo(name = "is_active")
    @PropertyName("is_active")
    @SerializedName("is_active")
    public boolean isActive = true;

    @ColumnInfo(name = "notes")
    @PropertyName("notes")
    @SerializedName("notes")
    public String notes;

    public Employee() {
        super();
        this.hireDate = System.currentTimeMillis();
        this.isActive = true;
    }

    @Override
    public String toString() {
        return fullName != null ? fullName : "";
    }
}
