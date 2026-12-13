package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.StockMovement;
import java.util.List;

@Dao
public interface StockMovementDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(StockMovement movement);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND is_deleted = 0 ORDER BY movement_date DESC, created_at DESC")
    LiveData<List<StockMovement>> getMovementsByProduct(String productId);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND store_id = :storeId AND is_deleted = 0 ORDER BY movement_date DESC, created_at DESC")
    List<StockMovement> getMovementsByProductAndStoreSync(String productId, String storeId);

    @Query("SELECT * FROM stock_movements WHERE reference_id = :referenceId AND is_deleted = 0")
    List<StockMovement> getMovementsByReferenceSync(String referenceId);
}
