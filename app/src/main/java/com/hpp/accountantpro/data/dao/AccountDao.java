package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.Account;
import java.util.List;

@Dao
public interface AccountDao {
    @Insert
    void insert(Account account);

    @Update
    void update(Account account);

    @Query("SELECT * FROM accounts ORDER BY code ASC")
    LiveData<List<Account>> getAllAccounts();

    // تحديث الرصيد باستخدام UUID
    @Query("UPDATE accounts SET current_balance = current_balance + :amount WHERE id = :accountId")
    void updateAccountBalance(String accountId, double amount);

    @Query("SELECT code FROM accounts WHERE parent_id = :parentId ORDER BY code DESC LIMIT 1")
    String getMaxCodeInParent(String parentId);
    @Query("SELECT * FROM accounts LIMIT 1")
    List<Account> getAllAccountsSync();
    // أو
    @Query("SELECT COUNT(*) FROM accounts")
    int getCount();
    @Query("SELECT * FROM accounts WHERE code = :code LIMIT 1")
    Account getAccountByCodeSync(String code);

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    Account getAccountByIdSync(String id);

    @Query("SELECT * FROM accounts WHERE is_deleted = 0 ORDER BY code ASC")
    List<Account> getAllAccountsFullSync();

    @Query("SELECT * FROM accounts WHERE is_synced = 0 ORDER BY level ASC, code ASC")
    List<Account> getUnsyncedAccountsSync();

    @Query("UPDATE accounts SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE accounts SET current_balance = 0.0")
    void resetAllBalancesSync();

    @Query("UPDATE accounts SET current_balance = :balance WHERE id = :accountId")
    void setAccountBalanceSync(String accountId, double balance);
}
