package com.hpp.accountantpro.ui.accounts;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Account;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AccountsViewModel extends AndroidViewModel {
    private final AppRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public AccountsViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
    }

    public LiveData<List<Account>> getAllAccounts() {
        return repository.getAllAccounts();
    }

    public void addNewAccount(Account account) {
        repository.insertAccount(account);
    }

    public void addNewAccount(Account account, Runnable onSuccess, java.util.function.Consumer<String> onError) {
        repository.insertAccount(account, onSuccess, onError);
    }

    public void renameCustomAccount(String accountId, String newName, Runnable onSuccess, java.util.function.Consumer<String> onError) {
        repository.renameCustomAccount(accountId, newName, onSuccess, onError);
    }

    public void deleteCustomAccount(String accountId, Runnable onSuccess, java.util.function.Consumer<String> onError) {
        repository.deleteCustomAccount(accountId, onSuccess, onError);
    }

    // واجهة الاستجابة لتوليد الكود
    public interface OnCodeGeneratedListener {
        void onCodeGenerated(String code);
    }

    public void generateNextCode(Account parentAccount, OnCodeGeneratedListener listener) {
        if (parentAccount == null || parentAccount.id == null || parentAccount.code == null || listener == null) return;
        executor.execute(() -> {
            com.hpp.accountantpro.data.dao.AccountDao accountDao =
                    com.hpp.accountantpro.data.AppDatabase.getDatabase(getApplication()).accountDao();
            String maxCode = repository.getMaxCodeInParent(parentAccount.id);
            String nextCode;
            if (maxCode == null || maxCode.trim().isEmpty()) {
                nextCode = parentAccount.code.trim() + "01";
            } else {
                maxCode = maxCode.trim();
                try {
                    long current = Long.parseLong(maxCode);
                    nextCode = String.valueOf(current + 1);
                    if (nextCode.length() < maxCode.length()) {
                        nextCode = maxCode.substring(0, maxCode.length() - nextCode.length()) + nextCode;
                    }
                } catch (NumberFormatException e) {
                    nextCode = parentAccount.code.trim() + "01";
                }
            }
            int guard = 0;
            while (accountDao.getAccountByCodeSync(nextCode) != null && guard < 999) {
                try {
                    long val = Long.parseLong(nextCode);
                    String bumped = String.valueOf(val + 1);
                    if (bumped.length() < nextCode.length()) {
                        bumped = nextCode.substring(0, nextCode.length() - bumped.length()) + bumped;
                    }
                    nextCode = bumped;
                } catch (NumberFormatException e) {
                    nextCode = parentAccount.code.trim() + String.format(java.util.Locale.US, "%02d", guard + 1);
                }
                guard++;
            }
            com.hpp.accountantpro.data.dao.AccountDao accDao =
                    com.hpp.accountantpro.data.AppDatabase.getDatabase(getApplication()).accountDao();
            int guard = 0;
            while (accDao.getAccountByCodeSync(nextCode) != null && guard < 999) {
                try {
                    long current = Long.parseLong(nextCode);
                    nextCode = String.format(java.util.Locale.US, "%0" + nextCode.length() + "d", current + 1);
                } catch (NumberFormatException e) {
                    nextCode = com.hpp.accountantpro.data.AppDatabase.nextRank4Code(accDao, parentAccount.code, parentAccount.code);
                    break;
                }
                guard++;
            }
            if (accDao.getAccountByCodeSync(nextCode) != null) {
                nextCode = com.hpp.accountantpro.data.AppDatabase.nextRank4Code(accDao, parentAccount.code, parentAccount.code);
            }

            String finalCode = nextCode;
            new Handler(Looper.getMainLooper()).post(() -> listener.onCodeGenerated(finalCode));
        });
    }
}