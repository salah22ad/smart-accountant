package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.DocumentSequence;

@Dao
public interface SequenceDao {

    @Query("SELECT * FROM document_sequences WHERE doc_type = :docType AND fiscal_year = :fiscalYear LIMIT 1")
    DocumentSequence getSequenceSync(String docType, int fiscalYear);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(DocumentSequence sequence);

    @Update
    void update(DocumentSequence sequence);

    @Query("SELECT * FROM document_sequences WHERE doc_type = :docType AND employee_code = :employeeCode AND fiscal_year = :fiscalYear LIMIT 1")
    DocumentSequence getSequenceSync(String docType, String employeeCode, int fiscalYear);

}
