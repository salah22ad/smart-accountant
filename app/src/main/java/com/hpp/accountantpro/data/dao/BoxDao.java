package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.Box;

import java.util.List;

@Dao
public interface BoxDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Box box);

    @Update
    void update(Box box);

    // جلب كل الصناديق لملء القوائم (Spinners)
    @Query("SELECT * FROM boxes ORDER BY name ASC")
    LiveData<List<Box>> getAllBoxes();

    // جلب صندوق محدد
    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    LiveData<Box> getBoxById(String id);

    // دالة جوهرية: تحديث رصيد الصندوق مباشرة عند البيع أو الشراء
    // Amount يمكن أن يكون موجباً (قبض) أو سالباً (صرف)
    @Query("UPDATE boxes SET balance = balance + :amount WHERE id = :boxId")
    void updateBoxBalance(String boxId, double amount);

    // للتحقق من الرصيد الحالي قبل الصرف (Synchronous)
    @Query("SELECT balance FROM boxes WHERE id = :boxId")
    double getCurrentBalance(String boxId);
    @Query("SELECT * FROM boxes")
    List<Box> getAllBoxesSync();
    @Query("SELECT * FROM boxes WHERE currency_id = :currencyId")
    LiveData<List<Box>> getBoxesByCurrency(String currencyId);
    @Query("SELECT * FROM boxes WHERE id = :id LIMIT 1")
    Box getBoxByIdSync(String id);
    @Query("SELECT * FROM vouchers WHERE id = :boxId LIMIT 1")
    long getAccountIdByBoxId(String boxId);
}