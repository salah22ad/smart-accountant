package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.FiscalYear;
import java.util.List;

@Dao
public interface FiscalYearDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(FiscalYear fiscalYear);

    @Query("SELECT * FROM fiscal_years WHERE year = :year LIMIT 1")
    FiscalYear getByYearSync(int year);

    @Query("SELECT * FROM fiscal_years ORDER BY year DESC")
    List<FiscalYear> getAllSync();

    @Query("SELECT * FROM fiscal_years WHERE is_synced = 0")
    List<FiscalYear> getUnsyncedSync();

    @Query("UPDATE fiscal_years SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);
}
