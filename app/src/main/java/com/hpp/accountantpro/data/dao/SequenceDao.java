package com.hpp.accountantpro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.DocumentSequence;

@Dao
public interface SequenceDao {
    // Include archived documents and numeric suffixes longer than four digits.
    @Query("SELECT COALESCE(MAX(CAST(suffix AS INTEGER)),0) FROM (" +
            "SELECT substr(invoice_number,length(:stem)+1) suffix FROM invoice_headers WHERE invoice_number GLOB :stem || '*' " +
            "UNION ALL SELECT substr(voucher_number,length(:stem)+1) FROM vouchers WHERE voucher_number GLOB :stem || '*' " +
            "UNION ALL SELECT substr(entry_number,length(:stem)+1) FROM journal_entries WHERE entry_number GLOB :stem || '*' " +
            "UNION ALL SELECT substr(shift_number,length(:stem)+1) FROM cash_shifts WHERE shift_number GLOB :stem || '*') " +
            "WHERE suffix<>'' AND suffix NOT GLOB '*[^0-9]*'")
    long officialFloor(String stem);


    @Query("SELECT * FROM document_sequences WHERE doc_type = :docType AND fiscal_year = :fiscalYear LIMIT 1")
    DocumentSequence getSequenceSync(String docType, int fiscalYear);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(DocumentSequence sequence);

    @Update
    void update(DocumentSequence sequence);

    @Query("SELECT * FROM document_sequences WHERE doc_type = :docType AND employee_code = :employeeCode AND fiscal_year = :fiscalYear LIMIT 1")
    DocumentSequence getSequenceSync(String docType, String employeeCode, int fiscalYear);

}
