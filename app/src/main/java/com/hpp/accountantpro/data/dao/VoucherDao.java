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
    @Query("SELECT COUNT(*) FROM vouchers WHERE is_deleted = 0 AND is_synced = 1")
    int countPostedVouchersSync();

    // ===== Guest Data Check (Phase 2.2) =====
    @Query("SELECT COUNT(*) FROM vouchers WHERE is_deleted = 0 AND is_synced = 1")
    int countPostedVouchersForGuestCheckSync();

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE vouchers SET user_id = :newOwnerId, is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void updateAllVouchersOwnerSync(String newOwnerId, long now);
    
    @Query("DELETE FROM vouchers WHERE is_deleted = 0")
    void deleteAllVouchersSync();
}
