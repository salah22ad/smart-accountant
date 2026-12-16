package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.Store;
import java.util.List;

@Dao
public interface StoreDao {
    @Insert
    void insert(Store store);

    // --- الإضافة الجديدة ---
    @Query("SELECT * FROM stores ORDER BY name ASC")
    LiveData<List<Store>> getAllStores();
    @Query("SELECT * FROM stores LIMIT 1")
    List<Store> getAllStoresSync();

    @Query("SELECT * FROM stores WHERE is_deleted = 0 ORDER BY name ASC")
    List<Store> getAllStoresFullSync();
}