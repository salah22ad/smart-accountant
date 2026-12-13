package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Partner;
import java.util.List;

@Dao
public interface PartnerDao {
    @Insert
    void insert(Partner partner);

    @Update
    void update(Partner partner);

    @Query("SELECT * FROM partners WHERE id = :id LIMIT 1")
    Partner getPartnerByIdSync(String id);

    @Query("SELECT * FROM partners ORDER BY name ASC")
    LiveData<List<Partner>> getAllPartners();

    @Query("SELECT * FROM partners WHERE type = 'SUPPLIER' OR type = 'BOTH' ORDER BY name ASC")
    LiveData<List<Partner>> getAllSuppliers();

    @Query("SELECT account_id FROM partners WHERE id = :partnerId LIMIT 1")
    String getAccountId(String partnerId);

    @Query("UPDATE partners SET current_balance = current_balance - :amount WHERE id = :partnerId")
    void decreaseBalance(String partnerId, double amount);

    @Query("SELECT * FROM partners WHERE id = :partnerId LIMIT 1")
    LiveData<Partner> getPartnerById(String partnerId);

    @Query("UPDATE partners SET current_balance = current_balance + :amount WHERE id = :partnerId")
    void increaseBalance(String partnerId, double amount);
}
