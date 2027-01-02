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

    @Query("SELECT m.* FROM stock_movements m JOIN invoice_headers h ON h.id=m.reference_id " +
            "WHERE h.reference_invoice_id=:source AND h.status='POSTED' AND h.is_deleted=0 AND m.is_deleted=0 " +
            "AND h.type=:kind AND m.movement_type=:kind AND m.product_id=:product")
    List<StockMovement> returnedLots(String source,String kind,String product);

    class OperationRow {
        public String id,name,barcode,unitName,storeId,storeName,firstExpiry;
        public double quantity;
    }

    @Query("WITH lots AS (SELECT product_id,store_id,lot_expiry,ROUND(SUM(quantity_in-quantity_out),4) qty " +
           "FROM stock_movements WHERE is_deleted=0 AND lot_code<>'' AND lot_expiry<>'' " +
           "GROUP BY product_id,store_id,lot_code,lot_expiry HAVING qty>0), " +
           "totals AS (SELECT product_id,store_id,SUM(qty) tracked,MIN(lot_expiry) firstLot," +
           "SUM(CASE WHEN lot_expiry<:today THEN qty ELSE 0 END) expired FROM lots GROUP BY product_id,store_id), " +
           "stock AS (SELECT p.id,p.name,p.barcode,p.unit_name unitName,w.id storeId,w.name storeName,b.quantity book," +
           "COALESCE(t.expired,0) bad,t.firstLot,MAX(0,b.quantity-COALESCE(t.tracked,0)) legacy," +
           "CASE WHEN p.expiry_date>0 THEN date(p.expiry_date/1000,'unixepoch','+3 hours') END printed " +
           "FROM stock_balances b JOIN products p ON p.id=b.product_id JOIN stores w ON w.id=b.store_id " +
           "LEFT JOIN totals t ON t.product_id=p.id AND t.store_id=w.id " +
           "WHERE b.quantity>0 AND p.is_deleted=0 AND w.is_deleted=0 AND COALESCE(p.type,'')<>'SERVICE' " +
           "AND (:dispose OR p.is_active=1)), " +
           "summary AS (SELECT *,MIN(book,bad+CASE WHEN printed<:today THEN legacy ELSE 0 END) blocked," +
           "CASE WHEN legacy>0 AND (firstLot IS NULL OR printed<firstLot) THEN printed ELSE firstLot END firstExpiry FROM stock) " +
           "SELECT id,name,barcode,unitName,storeId,storeName,firstExpiry,ROUND(CASE WHEN :dispose THEN blocked ELSE book-blocked END,4) quantity " +
           "FROM summary WHERE quantity>0 ORDER BY CASE WHEN :dispose THEN firstExpiry END,name,storeName")
    LiveData<List<OperationRow>> operationRows(String today,boolean dispose);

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
