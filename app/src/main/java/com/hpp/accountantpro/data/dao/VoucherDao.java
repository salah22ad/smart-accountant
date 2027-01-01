package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Voucher;
import java.util.List;

@Dao
public interface VoucherDao {
    @Query("UPDATE vouchers SET cloud_revision=:revision, cloud_conflict=:conflict, is_synced=CASE WHEN updated_at IS :stamp AND :conflict=0 THEN 1 ELSE 0 END WHERE id=:id AND is_synced=0")
    void recordDelivery(String id, Long stamp, String revision, boolean conflict);

    @Query("SELECT voucher_number FROM vouchers WHERE cloud_conflict=1 AND is_synced=0 ORDER BY updated_at DESC")
    List<String> conflicts();

    @Query("SELECT * FROM vouchers WHERE cloud_conflict=1 AND is_synced=0 ORDER BY updated_at DESC")
    List<Voucher> disputedVouchers();

    @Query("UPDATE vouchers SET debt_split=NULL,cloud_conflict=0,updated_at=:now WHERE id=:id AND updated_at IS :stamp AND debt_split=:split AND is_synced=0 AND cloud_revision IS NULL AND cloud_conflict=1 AND is_deleted=0")
    int useAutomaticAllocation(String id,Long stamp,String split,long now);


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Voucher voucher);

    @Update
    void update(Voucher voucher);

    @Query("SELECT * FROM vouchers WHERE id = :id")
    LiveData<Voucher> getVoucherById(String id);

    @Query("SELECT * FROM vouchers WHERE type = :type AND is_deleted = 0 ORDER BY date DESC")
    LiveData<List<Voucher>> getVouchersByType(String type); // RECEIPT or PAYMENT

    @Query("SELECT * FROM vouchers WHERE partner_id = :partnerId AND is_deleted = 0 ORDER BY date DESC")
    LiveData<List<Voucher>> getVouchersByPartner(String partnerId);
    @Query("SELECT * FROM vouchers WHERE is_deleted = 0 ORDER BY created_at DESC")
    List<Voucher> getAllVouchers();

    @Query("SELECT * FROM vouchers WHERE id = :id LIMIT 1")
    Voucher getVoucherByIdSync(String id);

    @Query("SELECT * FROM vouchers WHERE is_synced = 0")
    List<Voucher> getUnsyncedVouchersSync();

    @Query("UPDATE vouchers SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("SELECT * FROM vouchers WHERE is_deleted = 0")
    List<Voucher> getAllActiveVouchersSync();

    @Query("SELECT COUNT(*) FROM vouchers WHERE box_id = :boxId")
    int countVouchersByBoxSync(String boxId);

    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")
    List<Voucher> getVouchersByInvoiceIdSync(String invoiceId);

    @Query("SELECT * FROM vouchers WHERE invoice_id = :invoiceId AND is_deleted = 0 ORDER BY created_at ASC")
    LiveData<List<Voucher>> getVouchersByInvoiceId(String invoiceId);

    // ===== Usage Limit: count vouchers (receipt + payment + manual) =====
    @Query("SELECT COUNT(*) FROM vouchers WHERE is_deleted = 0 AND COALESCE(invoice_id,'')=''")
    int countPostedVouchersSync();

    // ===== Guest Data Check (Phase 2.2) =====
    @Query("SELECT COUNT(*) FROM vouchers WHERE is_deleted = 0")
    int countPostedVouchersForGuestCheckSync();

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE vouchers SET user_id = :newOwnerId, is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void updateAllVouchersOwnerSync(String newOwnerId, long now);
    
    @Query("DELETE FROM vouchers WHERE is_deleted = 0")
    void deleteAllVouchersSync();
}
