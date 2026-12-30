package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.models.ProductWithStock;

import java.util.List;

@Dao
public interface ProductDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertImported(Product product);

    @Query("SELECT EXISTS(SELECT 1 FROM products WHERE barcode=:barcode COLLATE NOCASE " +
           "UNION ALL SELECT 1 FROM product_units WHERE barcode=:barcode COLLATE NOCASE)")
    boolean importConflict(String barcode);


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Product product);
    @Update
    void update(Product product);
    @Query("SELECT * FROM products WHERE barcode = :barcode AND is_deleted = 0 LIMIT 1")
    LiveData<Product> getProductByBarcode(String barcode);

    @Query("SELECT * FROM products WHERE barcode = :barcode AND is_deleted = 0 LIMIT 1")
    Product getProductByBarcodeSync(String barcode);

    // للتحقق السريع بدون LiveData (داخل Background Thread)
    @Query("SELECT count(*) FROM products WHERE barcode = :barcode AND is_deleted = 0")
    int checkBarcodeExists(String barcode);

    @Query("SELECT count(*) FROM products WHERE barcode = :barcode AND id != :excludeId AND is_deleted = 0")
    int checkBarcodeExistsExcluding(String barcode, String excludeId);

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    LiveData<Product> getProductById(String id);

    @Query("SELECT * FROM products WHERE is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Product>> getAllProducts();

    // --- دوال متزامنة (Sync) للـ Enhanced POS UI ---

    // جلب جميع المنتجات بشكل متزامن
    @Query("SELECT * FROM products WHERE is_deleted = 0 ORDER BY name ASC")
    List<Product> getAllProductsSync();

    // جلب المنتجات حسب الفئة
    @Query("SELECT * FROM products WHERE category_name = :categoryId AND is_deleted = 0 ORDER BY name ASC")
    List<Product> getProductsByCategorySync(String categoryId);

    // البحث عن المنتجات بشكل متزامن
    @Query("SELECT * FROM products WHERE is_deleted = 0 AND (name LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%') ORDER BY name ASC")
    List<Product> searchProductsSync(String query);

    // البحث عن المنتجات حسب الفئة
    @Query("SELECT * FROM products WHERE category_name = :categoryId AND is_deleted = 0 AND (name LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%') ORDER BY name ASC")
    List<Product> searchProductsByCategorySync(String query, String categoryId);


    // --- الدوال الجديدة للبحث والمبيعات ---

    // جلب المنتجات مع رصيدها الحالي (Left Join)
    // إذا لم يوجد رصيد يرجع 0
    @Query("SELECT p.*, COALESCE(SUM(s.quantity), 0) as totalQuantity " +
            "FROM products p " +
            "LEFT JOIN stock_balances s ON p.id = s.product_id " +
            "WHERE p.is_deleted = 0 AND (p.name LIKE '%' || :query || '%' OR p.barcode LIKE '%' || :query || '%' " +
            "OR EXISTS (SELECT 1 FROM product_units pu WHERE pu.product_id = p.id AND pu.is_deleted = 0 AND pu.barcode LIKE '%' || :query || '%')) " +
            "GROUP BY p.id " +
            "ORDER BY p.name ASC")
    LiveData<List<ProductWithStock>> searchProductsWithStock(String query);


    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    Product getProductByIdSync(String id);

    @Query("UPDATE products SET cost_price = :newCost, updated_at = :updatedAt, is_synced = 0 WHERE id = :productId")
    void updateCostPrice(String productId, double newCost, long updatedAt);

    @Query("SELECT p.*, COALESCE(SUM(s.quantity), 0.0) as totalQuantity " +
            "FROM products p " +
            "LEFT JOIN stock_balances s ON p.id = s.product_id " +
            "WHERE p.is_deleted = 0 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id " +
            "ORDER BY p.name ASC")
    List<ProductWithStock> getAllGoodsWithStockSync();

    @Query("SELECT p.*, COALESCE(SUM(s.quantity), 0.0) as totalQuantity " +
            "FROM products p " +
            "LEFT JOIN stock_balances s ON p.id = s.product_id AND s.store_id = :storeId " +
            "WHERE p.is_deleted = 0 AND (p.type IS NULL OR p.type != 'SERVICE') " +
            "GROUP BY p.id " +
            "ORDER BY p.name ASC")
    List<ProductWithStock> getGoodsWithStockInStoreSync(String storeId);

    @Query("SELECT * FROM products WHERE is_deleted = 0 AND is_active = 1 AND (type IS NULL OR type != 'SERVICE') " +
            "AND expiry_date IS NOT NULL AND expiry_date > 0 AND expiry_date <= :thresholdMillis " +
            "AND COALESCE((SELECT SUM(sb.quantity) FROM stock_balances sb WHERE sb.product_id = products.id), 0.0) > 0 " +
            "ORDER BY expiry_date ASC")
    List<Product> getExpiringProductsSync(long thresholdMillis);

    @Query("SELECT * FROM products WHERE is_synced = 0")
    List<Product> getUnsyncedProductsSync();

    @Query("UPDATE products SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("SELECT COUNT(*) FROM products WHERE default_store_id = :storeId AND is_deleted = 0")
    int countProductsByStoreSync(String storeId);

    @Query("SELECT * FROM products WHERE is_deleted = 0 ORDER BY name ASC, id ASC LIMIT :limit OFFSET :offset")
    List<Product> getProductsPageSync(int limit, int offset);

    // ===== Guest Migration (Phase 2.2) =====
    // products has NO owner column; ownership is company-scoped via the sync engine.
    // Mark all live rows unsynced so they re-push under the new company.
    @Query("UPDATE products SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllProductsUnsyncedSync(long now);
}
