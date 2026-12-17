package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.StockBalance;
import java.util.List;

@Dao
public interface StockDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(StockBalance stock);

    @Query("SELECT COALESCE(SUM(quantity), 0.0) FROM stock_balances WHERE product_id = :pId")
    double getQuantity(String pId);

    @Query("SELECT COALESCE(SUM(quantity), 0.0) FROM stock_balances WHERE product_id = :pId AND store_id = :sId")
    double getQuantityInStore(String pId, String sId);

    @Query("UPDATE stock_balances SET quantity = quantity - :qty, last_updated = :ts WHERE product_id = :pId")
    void decreaseStock(String pId, double qty, long ts);

    default void decreaseStock(String pId, double qty) {
        decreaseStock(pId, qty, System.currentTimeMillis());
    }

    @Query("UPDATE stock_balances SET quantity = quantity - :qty, last_updated = :ts WHERE product_id = :pId AND store_id = :sId")
    void decreaseStockInStore(String pId, String sId, double qty, long ts);

    @Query("UPDATE stock_balances SET quantity = quantity + :qty, last_updated = :ts WHERE product_id = :pId AND store_id = :sId")
    void increaseStock(String pId, String sId, double qty, long ts);

    default void increaseStock(String pId, String sId, double qty) {
        increaseStock(pId, sId, qty, System.currentTimeMillis());
    }

    @Query("SELECT * FROM stock_balances WHERE product_id = :pId AND store_id = :sId LIMIT 1")
    StockBalance getStockBalanceSync(String pId, String sId);

    @Query("DELETE FROM stock_balances")
    void deleteAllSync();

    @Query("SELECT * FROM stock_balances WHERE product_id = :productId")
    List<StockBalance> getBalancesForProductSync(String productId);
}
