package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.InvoiceDetail;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import java.util.List;

@Dao
public interface InvoiceDao {
    @Query("UPDATE invoice_headers SET cloud_revision=:revision, cloud_conflict=:conflict, is_synced=CASE WHEN updated_at IS :stamp AND :conflict=0 THEN 1 ELSE 0 END WHERE id=:id AND is_synced=0")
    void recordDelivery(String id, Long stamp, String revision, boolean conflict);

    @Query("SELECT invoice_number FROM invoice_headers WHERE cloud_conflict=1 AND is_synced=0 ORDER BY updated_at DESC")
    List<String> conflicts();

    @Query("SELECT * FROM invoice_headers WHERE is_synced=0 AND cloud_conflict=1 ORDER BY updated_at DESC")
    List<InvoiceHeader> disputedInvoices();

    @Query("SELECT d.price FROM invoice_details d JOIN invoice_headers h ON h.id=d.invoice_id " +
            "WHERE h.type='SALES' AND h.status='POSTED' AND h.is_deleted=0 AND d.is_deleted=0 " +
            "AND d.product_id=:product AND d.unit_id IS :unit AND h.currency_id IS :currency " +
            "AND h.id<>:current AND (:customer IS NULL OR h.partner_id=:customer) " +
            "AND d.conversion_factor=:factor AND d.quantity>0 AND d.price>=0 " +
            "ORDER BY h.date DESC,h.created_at DESC,d.created_at DESC,d.id DESC LIMIT 1")
    Double lastSalePrice(String product, String unit, String currency, String current, String customer, double factor);


    @Insert
    void insertHeader(InvoiceHeader header); // لا نحتاج لإرجاع long لأن الـ ID موجود مسبقاً (UUID)

    @Update
    void updateHeader(InvoiceHeader header);

    @Insert
    void insertDetail(InvoiceDetail detail);

    // حذف صنف من الفاتورة
    @Query("DELETE FROM invoice_details WHERE id = :detailId")
    void deleteDetailById(String detailId);

    // تحديث إجمالي الفاتورة تلقائياً بناءً على التفاصيل
    // G1-12: الصافي يطابق AccountingEngine تماماً (تقييد الخصم بـ [0, subTotal] + الضريبة غير السالبة + تقريب منزلتين)
    @Query("UPDATE invoice_headers SET " +
            "total_amount = (SELECT COALESCE(SUM(total), 0.0) FROM invoice_details WHERE invoice_id = :invoiceId), " +
            "net_amount = ROUND(MAX(0.0, (SELECT COALESCE(SUM(total), 0.0) FROM invoice_details WHERE invoice_id = :invoiceId) " +
            "- MIN((SELECT COALESCE(SUM(total), 0.0) FROM invoice_details WHERE invoice_id = :invoiceId), MAX(0.0, COALESCE(discount_amount, 0.0)))) " +
            "+ MAX(0.0, COALESCE(tax_amount, 0.0)), 2) " +
            "WHERE id = :invoiceId")
    void updateInvoiceTotal(String invoiceId);

    // جلب فاتورة واحدة (الرأس)
    @Query("SELECT * FROM invoice_headers WHERE id = :id LIMIT 1")
    LiveData<InvoiceHeader> getInvoiceHeaderById(String id);

    class Estimate {
        public double sales, cost, discount;
    }

    @Query("SELECT ROUND(SUM(d.total),2) AS sales, h.discount_amount AS discount, " +
            "ROUND(SUM(CASE WHEN p.type='SERVICE' THEN 0 ELSE p.cost_price * ROUND(d.quantity * " +
            "CASE WHEN d.conversion_factor>1.0001 THEN d.conversion_factor " +
            "WHEN u.conversion_factor>0 THEN u.conversion_factor WHEN d.conversion_factor>0 THEN d.conversion_factor " +
            "ELSE 1 END,4) END),2) AS cost FROM invoice_headers h " +
            "JOIN invoice_details d ON d.invoice_id=h.id JOIN products p ON p.id=d.product_id " +
            "LEFT JOIN product_units u ON u.id=d.unit_id AND TRIM(d.unit_id)<>'' " +
            "WHERE h.id=:invoiceId AND h.type='SALES' AND h.status='DRAFT' AND h.is_deleted=0 AND d.is_deleted=0 GROUP BY h.id")
    LiveData<Estimate> draftEstimate(String invoiceId);

    // جلب التفاصيل للعرض
    @Query("SELECT d.id, d.invoice_id, d.lot_code, d.lot_expiry, p.name as product_name, d.store_id, d.quantity, d.price, d.total, d.product_id, " +
            "COALESCE(d.unit_name, p.unit_name) as unit_name, d.unit_id, " +
            "CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END as conversion_factor " +
            "FROM invoice_details d JOIN products p ON d.product_id = p.id " +
            "WHERE d.invoice_id = :invoiceId AND d.is_deleted=0")
    LiveData<List<InvoiceDetailItem>> getInvoiceDetails(String invoiceId);

    // 1. الفواتير المسودة (الافتراضي)
    @Query("SELECT * FROM invoice_headers WHERE type = :type AND status = 'DRAFT' AND is_deleted = 0 ORDER BY created_at DESC")
    LiveData<List<InvoiceHeader>> getDraftInvoicesByType(String type);

    // 2. الفلترة المتقدمة (تاريخ + عميل)
    @Query("SELECT * FROM invoice_headers WHERE type = 'SALES' " +
            "AND (:partnerId IS NULL OR partner_id = :partnerId) " +
            "AND is_deleted = 0 " +
            "AND date BETWEEN :fromDate AND :toDate " +
            "ORDER BY date DESC")
    LiveData<List<InvoiceHeader>> getFilteredInvoices(String partnerId, long fromDate, long toDate);
    // جلب الفواتير المفتوحة فقط (المسودات) لعرضها في التابات (Multi-Tabs)
    @Query("SELECT * FROM invoice_headers WHERE status = 'DRAFT' AND is_deleted = 0 ORDER BY date DESC")
    LiveData<List<InvoiceHeader>> getDraftInvoices();

    @Query("SELECT * FROM invoice_headers WHERE id = :id LIMIT 1")
    InvoiceHeader getInvoiceHeaderByIdSync(String id);
    @Query("SELECT * FROM invoice_details WHERE invoice_id = :invId AND product_id = :pId LIMIT 1")
    InvoiceDetail getDetailByProductSync(String invId, String pId);

    @Query("SELECT * FROM invoice_details WHERE invoice_id = :invId AND product_id = :pId AND ((:unitId IS NULL AND unit_id IS NULL) OR unit_id = :unitId) LIMIT 1")
    InvoiceDetail getDetailByProductAndUnitSync(String invId, String pId, String unitId);
    @Query("SELECT COALESCE(SUM(total), 0) FROM invoice_details WHERE invoice_id = :invoiceId")
    double calculateTotalSync(String invoiceId);


    @Query("SELECT d.id, d.invoice_id, d.lot_code, d.lot_expiry, p.name as product_name, d.store_id, d.quantity, d.price, d.total, d.product_id, " +
            "COALESCE(d.unit_name, p.unit_name) as unit_name, d.unit_id, " +
            "CASE WHEN d.conversion_factor > 0 THEN d.conversion_factor ELSE 1.0 END as conversion_factor " +
            "FROM invoice_details d JOIN products p ON d.product_id = p.id WHERE d.invoice_id = :invoiceId AND d.is_deleted=0")
    List<InvoiceDetailItem> getInvoiceDetailsSync(String invoiceId);
    @Update
    void updateDetail(InvoiceDetail detail);

    @Query("SELECT * FROM invoice_details WHERE id = :id LIMIT 1")
    InvoiceDetail getDetailByIdSync(String id);

    @Query("SELECT * FROM invoice_headers WHERE type = :type AND status = 'POSTED' AND is_deleted = 0 ORDER BY date DESC LIMIT :limit")
    List<InvoiceHeader> getPostedInvoicesByTypeSync(String type, int limit);

    @Query("SELECT * FROM invoice_headers WHERE type = :type AND status = 'DRAFT' AND is_deleted = 0 ORDER BY created_at DESC")
    List<InvoiceHeader> getDraftInvoicesByTypeSync(String type);

    @Query("DELETE FROM invoice_headers WHERE id = :invoiceId")
    void deleteHeaderById(String invoiceId);

    @Query("DELETE FROM invoice_details WHERE invoice_id = :invoiceId")
    void deleteDetailsByInvoiceIdSync(String invoiceId);

    @Query("SELECT * FROM invoice_details WHERE invoice_id = :invoiceId")
    List<InvoiceDetail> getRawDetailsByInvoiceIdSync(String invoiceId);

    @Query("SELECT * FROM invoice_headers WHERE status = 'POSTED' AND is_synced = 0")
    List<InvoiceHeader> getUnsyncedPostedHeadersSync();

    @Query("UPDATE invoice_headers SET is_synced = 1 WHERE id = :id")
    void markHeaderSyncedSync(String id);

    @Query("SELECT * FROM invoice_headers WHERE status = 'POSTED' AND is_deleted = 0 AND type IN ('SALES_RETURN', 'PURCHASE_RETURN') AND paid_amount > 0")
    List<InvoiceHeader> getPostedCashReturnsSync();

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE reference_invoice_id = :invoiceId AND status = 'POSTED' AND is_deleted = 0 AND type IN ('SALES_RETURN', 'PURCHASE_RETURN')")
    int countPostedReturnsForInvoiceSync(String invoiceId);

    @Query("SELECT COALESCE(SUM(d.quantity), 0.0) FROM invoice_details d " +
           "JOIN invoice_headers h ON h.id = d.invoice_id " +
           "WHERE h.reference_invoice_id = :invoiceId AND h.status = 'POSTED' AND h.is_deleted = 0 " +
           "AND h.type IN ('SALES_RETURN', 'PURCHASE_RETURN') " +
           "AND d.product_id = :productId AND d.is_deleted=0 " +
           "AND ((:unitId IS NULL AND d.unit_id IS NULL) OR d.unit_id = :unitId)")
    double getReturnedQuantitySync(String invoiceId, String productId, String unitId);

    @Query("SELECT COUNT(*) FROM invoice_headers WHERE box_id = :boxId")
    int countInvoicesByBoxSync(String boxId);

    @Query("SELECT COUNT(*) FROM invoice_details WHERE store_id = :storeId")
    int countDetailsByStoreSync(String storeId);

    // نسخة مع callback للـ Enhanced POS UI
    default void getInvoiceDetails(String invoiceId, OnInvoiceDetailsCallback callback) {
        List<InvoiceDetailItem> details = getInvoiceDetailsSync(invoiceId);
        callback.onDetailsLoaded(details);
    }

    // واجهة callback للـ details
    public interface OnInvoiceDetailsCallback {
        void onDetailsLoaded(List<InvoiceDetailItem> details);
    }


    @Query("UPDATE invoice_headers SET due_date=:ms WHERE id=:id AND status='DRAFT' AND (:ms IS NULL OR date IS NULL OR :ms>=date)")
    void updateDueDateSync(String id, Long ms);

    @Query("UPDATE invoice_headers SET installment_count=:count WHERE id=:id AND type='SALES' AND status='DRAFT' " +
            "AND is_deleted=0 AND (:count=0 OR (:count BETWEEN 2 AND 120 AND partner_id IS NOT NULL " +
            "AND payment_type='CREDIT' AND due_date>=date))")
    int planInstallments(String id,int count);

    @Query("UPDATE invoice_headers SET date=:ms, due_date=CASE WHEN due_date>=:ms THEN due_date END WHERE id=:id AND status='DRAFT'")
    void updateDateSync(String id, long ms);

    // ===== Usage Limit: count posted invoices only =====
    @Query("SELECT COUNT(*) FROM invoice_headers WHERE status = 'POSTED' AND is_deleted = 0")
    int countPostedInvoicesSync();

    // ===== Guest Data Check (Phase 2.2) =====
    @Query("SELECT COUNT(*) FROM invoice_headers WHERE status = 'POSTED' AND is_deleted = 0")
    int countPostedInvoicesForGuestCheckSync();

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE invoice_headers SET user_id = :newOwnerId, is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void updateAllInvoicesOwnerSync(String newOwnerId, long now);
    
    @Query("DELETE FROM invoice_headers WHERE is_deleted = 0")
    void deleteAllInvoicesSync();
}