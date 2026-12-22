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

    @Query("SELECT * FROM accounts WHERE is_deleted = 0 ORDER BY code ASC")
    LiveData<List<Account>> getAllAccounts();

    // تحديث الرصيد باستخدام UUID
    @Query("UPDATE accounts SET current_balance = current_balance + :amount WHERE id = :accountId")
    void updateAccountBalance(String accountId, double amount);

    @Query("SELECT code FROM accounts WHERE parent_id = :parentId ORDER BY LENGTH(code) DESC, code DESC LIMIT 1")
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

    // حسابات كشف الحساب: من الرتبة الثالثة فما فوق، نشطة وغير محذوفة، مرتبة بالكود
    @Query("SELECT * FROM accounts WHERE is_deleted = 0 AND is_active = 1 AND level >= :minLevel ORDER BY code ASC")
    List<Account> getAccountsByMinLevelSync(int minLevel);

    @Query("SELECT * FROM accounts WHERE is_synced = 0 ORDER BY level ASC, code ASC")
    List<Account> getUnsyncedAccountsSync();

    @Query("UPDATE accounts SET is_synced = 1 WHERE id = :id")
    void markSyncedSync(String id);

    @Query("UPDATE accounts SET current_balance = 0.0")
    void resetAllBalancesSync();

    @Query("UPDATE accounts SET current_balance = :balance WHERE id = :accountId")
    void setAccountBalanceSync(String accountId, double balance);

    @Query("UPDATE accounts SET is_system = 1 WHERE code IN (:codes)")
    void markSystemAccountsByCodesSync(List<String> codes);

    @Query("UPDATE accounts SET name = :newName, is_synced = 0, updated_at = :updatedAt WHERE id = :accountId AND is_system = 0")
    void renameCustomAccountSync(String accountId, String newName, long updatedAt);

    @Query("UPDATE accounts SET is_deleted = 1, is_active = 0, is_synced = 0, updated_at = :updatedAt WHERE id = :accountId AND is_system = 0")
    void softDeleteCustomAccountSync(String accountId, long updatedAt);

    @Query("SELECT COUNT(*) FROM accounts WHERE parent_id = :accountId AND is_deleted = 0")
    int countActiveChildrenSync(String accountId);

    @Query("SELECT COUNT(*) FROM journal_entry_lines WHERE account_id = :accountId AND is_deleted = 0")
    int countJournalLinesForAccountSync(String accountId);

    @Query("SELECT COUNT(*) FROM partners WHERE account_id = :accountId AND is_deleted = 0")
    int countPartnersForAccountSync(String accountId);

    @Query("SELECT COUNT(*) FROM boxes WHERE account_id = :accountId AND is_deleted = 0")
    int countBoxesForAccountSync(String accountId);

    @Query("SELECT COUNT(*) FROM vouchers WHERE account_id = :accountId AND is_deleted = 0")
    int countVouchersForAccountSync(String accountId);

    @Query("SELECT COUNT(*) FROM employees WHERE account_id = :accountId AND is_deleted = 0")
    int countEmployeesForAccountSync(String accountId);


@Query("UPDATE journal_entry_lines SET account_id = :newAccountId, is_synced = 0, updated_at = :updatedAt WHERE account_id = :oldAccountId AND is_deleted = 0")
void reassignJournalEntryLinesAccountSync(String oldAccountId, String newAccountId, long updatedAt);

default void reassignJournalAccountSync(String oldAccountId, String newAccountId) {
    if (oldAccountId == null || newAccountId == null || oldAccountId.equals(newAccountId)) return;
    reassignJournalEntryLinesAccountSync(oldAccountId, newAccountId, System.currentTimeMillis());
}
}
