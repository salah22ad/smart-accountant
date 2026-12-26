package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Store;
import java.util.List;

@Dao
public interface StoreDao {
    @Insert
    void insert(Store store);

    // --- الإضافة الجديدة ---
    @Query("SELECT * FROM stores WHERE is_deleted = 0 ORDER BY name ASC")
    LiveData<List<Store>> getAllStores();

    // G1-15: جميع المخازن النشطة (أزيل LIMIT 1 المضلل) — الافتراضي عبر getDefaultStoreSync()
    @Query("SELECT * FROM stores WHERE is_deleted = 0 ORDER BY name ASC")
    List<Store> getAllStoresSync();

    @Update
    void update(Store store);

    @Query("SELECT * FROM stores WHERE id = :id LIMIT 1")
    Store getStoreByIdSync(String id);

    @Query("SELECT * FROM stores WHERE is_deleted = 0 ORDER BY name ASC")
    List<Store> getAllStoresFullSync();

    // المخزن الافتراضي الصريح (أول مخزن نشط أبجدياً)
    @Query("SELECT * FROM stores WHERE is_deleted = 0 ORDER BY name ASC LIMIT 1")
    Store getDefaultStoreSync();

    @Query("SELECT * FROM stores WHERE is_synced = 0")
    List<Store> getUnsyncedStoresSync();

    @Query("UPDATE stores SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("DELETE FROM stores WHERE id = :id")
    void deleteStoreByIdSync(String id);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE stores SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllStoresUnsyncedSync(long now);
}