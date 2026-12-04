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

    @Query("SELECT * FROM vouchers WHERE type = :type ORDER BY date DESC")
    LiveData<List<Voucher>> getVouchersByType(String type); // RECEIPT or PAYMENT

    @Query("SELECT * FROM vouchers WHERE partner_id = :partnerId ORDER BY date DESC")
    LiveData<List<Voucher>> getVouchersByPartner(String partnerId);
       @Query("SELECT * FROM vouchers ORDER BY created_at DESC")
    List<Voucher> getAllVouchers();

}
