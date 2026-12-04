package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.StockBalance;

@Dao
public interface StockDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(StockBalance stock);

    // التحقق من الرصيد (مفاتيح UUID)
//    @Query("SELECT quantity FROM stock_balances WHERE product_id = :pId AND store_id = :sId")
//    double getQuantity(String pId, String sId);
//    @Query("UPDATE stock_balances SET quantity = quantity - :qty WHERE product_id = :pId AND store_id = :sId")
//    void decreaseStock(String pId, String sId, double qty);
    @Query("SELECT quantity FROM stock_balances WHERE product_id = :pId ")
    double getQuantity(String pId);

    @Query("UPDATE stock_balances SET quantity = quantity - :qty WHERE product_id = :pId ")
    void decreaseStock(String pId, double qty);

    @Query("UPDATE stock_balances SET quantity = quantity + :qty WHERE product_id = :pId AND store_id = :sId")
    void increaseStock(String pId, String sId, double qty);
}