package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.hpp.accountantpro.data.entities.BalanceSnapshot;
import java.util.List;

@Dao
public interface BalanceSnapshotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertAll(List<BalanceSnapshot> snapshots);

    @Query("SELECT * FROM balance_snapshots WHERE fiscal_year = :fiscalYear")
    List<BalanceSnapshot> getByYearSync(int fiscalYear);

    @Query("SELECT * FROM balance_snapshots WHERE is_synced = 0")
    List<BalanceSnapshot> getUnsyncedSync();

    @Query("UPDATE balance_snapshots SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);
}
