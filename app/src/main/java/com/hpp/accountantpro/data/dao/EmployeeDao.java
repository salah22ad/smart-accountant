package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Employee;
import java.util.List;

@Dao
public interface EmployeeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Employee employee);

    @Update
    void update(Employee employee);

    @Query("SELECT * FROM employees WHERE is_deleted = 0 ORDER BY full_name ASC")
    LiveData<List<Employee>> getAllEmployees();

    @Query("SELECT * FROM employees WHERE is_deleted = 0 ORDER BY full_name ASC")
    List<Employee> getAllEmployeesSync();

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    Employee getEmployeeByIdSync(String id);

    @Query("SELECT * FROM employees WHERE is_synced = 0")
    List<Employee> getUnsyncedEmployeesSync();

    @Query("UPDATE employees SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE employees SET current_balance = :balance WHERE id = :employeeId")
    void setEmployeeBalanceSync(String employeeId, double balance);

    @Query("UPDATE employees SET is_deleted = 1, is_active = 0, is_synced = 0, updated_at = :updatedAt WHERE id = :id")
    void softDeleteEmployeeSync(String id, long updatedAt);
}
