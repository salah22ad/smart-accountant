package com.hpp.accountantpro.data.entities;
import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
@Entity(tableName = "fixed_asset_categories")
public class FixedAssetCategory {
    @PrimaryKey @NonNull @ColumnInfo(name = "id") public String id = "";
    @ColumnInfo(name = "name_ar") public String nameAr;
    @ColumnInfo(name = "name_en") public String nameEn;
    @ColumnInfo(name = "asset_code") public String assetCode;
    @ColumnInfo(name = "contra_code") public String contraCode;
    @ColumnInfo(name = "expense_code") public String expenseCode;
    @ColumnInfo(name = "sort_order") public int sortOrder;
    @ColumnInfo(name = "is_system") public boolean isSystem;
    public FixedAssetCategory() {}
}
