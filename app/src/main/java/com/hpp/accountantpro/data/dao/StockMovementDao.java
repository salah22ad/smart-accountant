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

    @Query("SELECT COALESCE(SUM(qty),0) FROM (SELECT SUM(quantity_in-quantity_out) AS qty " +
           "FROM stock_movements WHERE product_id=:product AND store_id=:store AND is_deleted=0 " +
           "AND lot_code<>'' AND lot_expiry<>'' AND lot_expiry<:day GROUP BY lot_code,lot_expiry HAVING qty>0)")
    double expiredStock(String product,String store,String day);

    @Query("SELECT lot_code AS code, lot_expiry AS expiry, MIN(SUM(quantity_in-quantity_out), SUM(CASE WHEN movement_date<=:at THEN quantity_in ELSE 0 END - quantity_out)) AS available " +
           "FROM stock_movements WHERE product_id=:product AND store_id=:store AND is_deleted=0 " +
           "AND lot_code<>'' AND lot_expiry>=:day " +
           "GROUP BY lot_code,lot_expiry HAVING available>0 ORDER BY lot_expiry,lot_code")
    List<com.hpp.accountantpro.accounting.LotIssue> availableLots(String product,String store,long at,String day);

    @Query("SELECT COALESCE(SUM(quantity_in-quantity_out),0) FROM stock_movements " +
           "WHERE product_id=:product AND store_id=:store AND is_deleted=0 AND lot_code=:code AND lot_expiry=:expiry")
    double batchBalance(String product,String store,String code,String expiry);

    @Query("SELECT COALESCE(SUM(qty),0) FROM (SELECT SUM(quantity_in-quantity_out) AS qty " +
           "FROM stock_movements WHERE product_id=:product AND store_id=:store AND is_deleted=0 " +
           "AND lot_code<>'' AND lot_expiry<>'' GROUP BY lot_code,lot_expiry HAVING qty>0)")
    double trackedBalance(String product,String store);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND is_deleted = 0 ORDER BY movement_date DESC, created_at DESC")
    LiveData<List<StockMovement>> getMovementsByProduct(String productId);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND is_deleted = 0 ORDER BY movement_date DESC, created_at DESC")
    List<StockMovement> getMovementsByProductSync(String productId);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND store_id = :storeId AND is_deleted = 0 ORDER BY movement_date DESC, created_at DESC")
    List<StockMovement> getMovementsByProductAndStoreSync(String productId, String storeId);

    @Query("SELECT * FROM stock_movements WHERE reference_id = :referenceId AND is_deleted = 0")
    List<StockMovement> getMovementsByReferenceSync(String referenceId);

    @Query("SELECT * FROM stock_movements WHERE id = :id LIMIT 1")
    StockMovement getMovementByIdSync(String id);

    @Query("SELECT * FROM stock_movements WHERE is_synced = 0 ORDER BY movement_date ASC")
    List<StockMovement> getUnsyncedMovementsSync();

    @Query("UPDATE stock_movements SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("SELECT COUNT(*) FROM stock_movements WHERE is_deleted = 0")
    int countActiveMovementsSync();
    @Query("SELECT COUNT(*) FROM stock_movements WHERE store_id = :storeId")
    int countMovementsByStoreSync(String storeId);

   @Query("SELECT COALESCE(SUM(quantity_in - quantity_out), 0.0) FROM stock_movements "
            + "WHERE product_id = :productId AND store_id = :storeId AND is_synced = 0 AND is_deleted = 0")
    double getUnsyncedNetQtySync(String productId, String storeId);

    // P3-5: حركات الصنف داخل فترة (كارت حركة الصنف) — مرتبة تصاعدياً لحساب الرصيد الجاري
    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND is_deleted = 0 " +
            "AND movement_date BETWEEN :from AND :to ORDER BY movement_date ASC, created_at ASC")
    List<StockMovement> getMovementsByProductInRangeSync(String productId, long from, long to);

    // P3-5: صافي كمية الصنف قبل بداية الفترة (رصيد افتتاحي)
    @Query("SELECT COALESCE(SUM(quantity_in - quantity_out), 0.0) FROM stock_movements " +
            "WHERE product_id = :productId AND is_deleted = 0 AND movement_date < :from")
    double getNetQtyBeforeSync(String productId, long from);

    @Query("SELECT product_id AS productId, store_id AS storeId, " +
            "COALESCE(SUM(quantity_in - quantity_out), 0.0) AS netQty, " +
            "COALESCE(MAX(movement_date), 0) AS lastDate " +
            "FROM stock_movements WHERE is_deleted = 0 GROUP BY product_id, store_id")
    List<StockAggregateRow> getStockAggregatesSync();

    class StockAggregateRow {
        public String productId;
        public String storeId;
        public double netQty;
        public long lastDate;
    }

    // ---- Stock Card (executive rebuild) ----
    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND movement_date >= :from AND movement_date <= :to AND is_deleted = 0 ORDER BY movement_date ASC, created_at ASC")
    List<StockMovement> getMovementsByProductInRangeAscSync(String productId, long from, long to);

    @Query("SELECT * FROM stock_movements WHERE product_id = :productId AND store_id = :storeId AND movement_date >= :from AND movement_date <= :to AND is_deleted = 0 ORDER BY movement_date ASC, created_at ASC")
    List<StockMovement> getMovementsByProductStoreInRangeSync(String productId, String storeId, long from, long to);

    @Query("SELECT COALESCE(SUM(quantity_in - quantity_out), 0) FROM stock_movements WHERE product_id = :productId AND store_id = :storeId AND movement_date < :before AND is_deleted = 0")
    double getNetQtyBeforeByStoreSync(String productId, String storeId, long before);

    @Query("SELECT product_id AS productId, store_id AS storeId, SUM(quantity_in - quantity_out) AS netQty FROM stock_movements WHERE is_deleted = 0 AND movement_date <= :to GROUP BY product_id, store_id")
    List<com.hpp.accountantpro.data.models.ProductStoreNetQty> getNetQtyByProductStoreSync(long to);

    @Query("SELECT product_id AS productId, store_id AS storeId, SUM(quantity_in) AS totalIn, SUM(quantity_out) AS totalOut FROM stock_movements WHERE is_deleted = 0 AND movement_date >= :from AND movement_date <= :to GROUP BY product_id, store_id")
    List<com.hpp.accountantpro.data.models.ProductStoreFlow> getFlowByProductStoreSync(long from, long to);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("DELETE FROM stock_movements WHERE is_deleted = 0")
    void deleteAllMovementsSync();
}
