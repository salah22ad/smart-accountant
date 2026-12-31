package com.hpp.accountantpro.data.dao;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.FixedAssetCategory;
import java.util.List;
@Dao
public interface FixedAssetCategoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) void insertIgnore(FixedAssetCategory c);
    @Query("SELECT * FROM fixed_asset_categories ORDER BY sort_order ASC") List<FixedAssetCategory> allSync();
    @Query("SELECT * FROM fixed_asset_categories WHERE id = :id LIMIT 1") FixedAssetCategory byIdSync(String id);
}
