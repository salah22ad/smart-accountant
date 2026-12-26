package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.Currency;

import java.util.List;

@Dao
public interface CurrencyDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Currency currency);

    @Update
    void update(Currency currency);

    // جلب كل العملات، مع وضع العملة الأساسية في البداية
    @Query("SELECT * FROM currencies WHERE is_deleted = 0 ORDER BY is_base_currency DESC, name ASC")
    LiveData<List<Currency>> getAllCurrencies();

    // جلب العملة الأساسية (للحسابات والتحويلات)
    @Query("SELECT * FROM currencies WHERE is_base_currency = 1 AND is_deleted = 0 LIMIT 1")
    Currency getBaseCurrencySync();

    @Query("SELECT * FROM currencies WHERE id = :id LIMIT 1")
    LiveData<Currency> getCurrencyById(String id);

    // جلب العملة بالكود (مثلاً عند قراءة Excel)
    @Query("SELECT * FROM currencies WHERE code = :code LIMIT 1")
    Currency getCurrencyByCode(String code);

    @Query("SELECT * FROM currencies WHERE code = :code LIMIT 1")
    Currency getCurrencyByCodeSync(String code);

    @Query("SELECT * FROM currencies WHERE id = :id LIMIT 1")
    Currency getCurrencyByIdSync(String id);

    @Query("UPDATE currencies SET is_base_currency = 0")
    void clearBaseCurrencyFlags();

    @Query("SELECT * FROM currencies ORDER BY is_base_currency DESC, name ASC")
    List<Currency> getAllCurrenciesSync();

    // العملات النشطة للواجهات — تبقى getAllCurrenciesSync وgetCurrencyByCodeSync شاملتين
    // لأن CloudSyncEngine وCountryCurrencyResolver تحتاجان رؤية المحذوف منطقياً (Tombstones/منع التكرار)
    @Query("SELECT * FROM currencies WHERE is_deleted = 0 ORDER BY is_base_currency DESC, name ASC")
    List<Currency> getAllActiveCurrenciesSync();

    @Query("SELECT * FROM currencies WHERE is_synced = 0")
    List<Currency> getUnsyncedCurrenciesSync();

    @Query("UPDATE currencies SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    // ===== Guest Migration (Phase 2.2) =====
    @Query("UPDATE currencies SET is_synced = 0, updated_at = :now WHERE is_deleted = 0")
    void markAllCurrenciesUnsyncedSync(long now);
}
