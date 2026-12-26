package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.ProductUnit;

import java.util.List;

@Dao
public interface ProductUnitDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(ProductUnit unit);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<ProductUnit> units);

    @Update
    void update(ProductUnit unit);

    @Query("DELETE FROM product_units WHERE id = :id")
    void deleteById(String id);

    @Query("DELETE FROM product_units WHERE product_id = :productId")
    void deleteByProductId(String productId);

    @Query("SELECT * FROM product_units WHERE product_id = :productId AND is_deleted = 0 ORDER BY sort_order ASC, conversion_factor ASC")
    LiveData<List<ProductUnit>> getUnitsForProduct(String productId);

    @Query("SELECT * FROM product_units WHERE product_id = :productId AND is_deleted = 0 ORDER BY sort_order ASC, conversion_factor ASC")
    List<ProductUnit> getUnitsForProductSync(String productId);

    @Query("SELECT * FROM product_units WHERE is_deleted = 0 ORDER BY product_id ASC, conversion_factor DESC")
    List<ProductUnit> getAllActiveUnitsSync();

    @Query("SELECT * FROM product_units WHERE id = :id LIMIT 1")
    ProductUnit getUnitByIdSync(String id);

    @Query("SELECT * FROM product_units WHERE barcode = :barcode AND is_deleted = 0 LIMIT 1")
    ProductUnit getUnitByBarcodeSync(String barcode);

    @Query("SELECT COUNT(*) FROM product_units WHERE barcode = :barcode AND is_deleted = 0 AND product_id != :excludeProductId")
    int countBarcodeInOtherProductsSync(String barcode, String excludeProductId);

    @Query("SELECT COUNT(*) FROM product_units WHERE barcode = :barcode AND is_deleted = 0")
    int countBarcodeAnywhereSync(String barcode);

    @Query("UPDATE product_units SET cost_price = ROUND(:baseCost * conversion_factor, 2), updated_at = :updatedAt, is_synced = 0 WHERE product_id = :productId AND is_deleted = 0")
    void updateUnitCostsFromBaseSync(String productId, double baseCost, long updatedAt);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE product_units SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllProductUnitsUnsyncedSync(long now);
}
