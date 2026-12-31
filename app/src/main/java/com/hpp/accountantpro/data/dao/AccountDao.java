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

    class LedgerRow extends Account {
        public double debitSum;
        public double creditSum;
    }

    // Include the original and its reversing entry exactly once. Aggregate before
    // climbing the tree, then apply the nature of each destination account.
    @Query("WITH RECURSIVE net AS (SELECT l.account_id AS leaf, SUM(ROUND(l.debit*100)) AS dr,SUM(ROUND(l.credit*100)) AS cr " +
            "FROM journal_entry_lines l JOIN journal_entries e ON e.id=l.journal_entry_id " +
            "WHERE e.is_deleted=0 AND l.is_deleted=0 AND e.status IN ('POSTED','REVERSED') GROUP BY l.account_id), " +
            "tree(leaf,node) AS (SELECT leaf,leaf FROM net UNION SELECT t.leaf,a.parent_id FROM tree t " +
            "JOIN accounts a ON a.id=t.node WHERE a.parent_id IS NOT NULL), " +
            "totals AS (SELECT node,SUM(dr-cr) AS amount,SUM(dr) AS drSum,SUM(cr) AS crSum FROM tree JOIN net USING(leaf) GROUP BY node) " +
            "SELECT a.id,a.created_at,a.updated_at,a.is_synced,a.is_deleted,a.name,a.code,a.parent_id,a.type,a.nature," +
            "a.level,a.is_leaf,a.is_active,a.is_system,a.code_status,a.requested_code,a.code_confirmed_at,a.created_by_code," +
            "COALESCE(t.drSum,0)/100.0 AS debitSum, COALESCE(t.crSum,0)/100.0 AS creditSum, COALESCE(t.amount,0) / (CASE a.nature WHEN 'CREDIT' THEN -100.0 ELSE 100.0 END) AS current_balance " +
            "FROM accounts a LEFT JOIN totals t ON t.node=a.id WHERE a.is_deleted=0 ORDER BY a.code")
    LiveData<List<LedgerRow>> observeLedgerTree();

    @Query("UPDATE partners SET current_balance=(SELECT current_balance FROM accounts WHERE id=:id) WHERE account_id=:id")
    void syncPartner(String id);

    @Query("UPDATE employees SET current_balance=(SELECT current_balance FROM accounts WHERE id=:id) WHERE account_id=:id")
    void syncEmployee(String id);

    default void syncLinkedBalances(String id) {
        syncPartner(id);
        syncEmployee(id);
    }

    // تحديث الرصيد باستخدام UUID
    @Query("UPDATE accounts SET current_balance = current_balance + :amount WHERE id = :accountId")
    void updateAccountBalance(String accountId, double amount);

    @Query("SELECT code FROM accounts WHERE parent_id = :parentId ORDER BY LENGTH(code) DESC, code DESC LIMIT 1")
    String getMaxCodeInParent(String parentId);
    @Query("SELECT * FROM accounts WHERE is_deleted=0 ORDER BY code")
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

    @Query("UPDATE accounts SET name = :newName, is_synced = 0, updated_at = :updatedAt WHERE id = :accountId AND is_system = 0 AND code NOT IN (SELECT asset_code FROM fixed_asset_categories UNION SELECT contra_code FROM fixed_asset_categories UNION SELECT expense_code FROM fixed_asset_categories)")
    void renameCustomAccountSync(String accountId, String newName, long updatedAt);

    @Query("UPDATE accounts SET is_deleted = 1, is_active = 0, is_synced = 0, updated_at = :updatedAt WHERE id = :accountId AND is_system = 0 AND code NOT IN (SELECT asset_code FROM fixed_asset_categories UNION SELECT contra_code FROM fixed_asset_categories UNION SELECT expense_code FROM fixed_asset_categories)")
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
    @Query("SELECT COUNT(*) FROM fixed_asset_categories WHERE asset_code = :code OR contra_code = :code OR expense_code = :code")
    int countCategoriesUsingCodeSync(String code);

    @Query("SELECT id FROM fixed_asset_categories WHERE asset_code = :code OR contra_code = :code OR expense_code = :code LIMIT 1")
    String firstCategoryUsingCodeSync(String code);

}
