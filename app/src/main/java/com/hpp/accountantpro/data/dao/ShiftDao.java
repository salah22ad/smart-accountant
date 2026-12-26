package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.hpp.accountantpro.data.entities.CashShift;

import java.util.List;

@Dao
public interface ShiftDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(CashShift shift);

    @Update
    void update(CashShift shift);

    @Query("SELECT * FROM cash_shifts WHERE id = :shiftId LIMIT 1")
    CashShift getByIdSync(String shiftId);

    @Query("SELECT * FROM cash_shifts WHERE user_id = :userId AND status = 'OPEN' ORDER BY opened_at DESC LIMIT 1")
    CashShift getOpenShiftForUserSync(String userId);

    @Query("SELECT * FROM cash_shifts WHERE box_id = :boxId AND status = 'OPEN' ORDER BY opened_at DESC LIMIT 1")
    CashShift getOpenShiftForBoxSync(String boxId);

    @Query("SELECT * FROM cash_shifts WHERE status = 'PENDING_HANDOVER' ORDER BY closed_at DESC")
    LiveData<List<CashShift>> getPendingHandoverShifts();

    @Query("SELECT * FROM cash_shifts WHERE status = 'PENDING_HANDOVER' ORDER BY closed_at DESC")
    List<CashShift> getPendingHandoverShiftsSync();

    @Query("SELECT * FROM cash_shifts ORDER BY opened_at DESC")
    LiveData<List<CashShift>> getAllShifts();

    @Query("SELECT * FROM cash_shifts WHERE is_synced = 0 ORDER BY updated_at ASC")
    List<CashShift> getUnsyncedShiftsSync();
}
