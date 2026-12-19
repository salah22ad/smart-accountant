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
        executor.execute(() -> {
            // جلب أكبر كود موجود تحت هذا الأب
            String maxCode = repository.getMaxCodeInParent(parentAccount.id);
            String nextCode;

            if (maxCode == null) {
                // الحالة 1: هذا أول ابن (مثلاً الأب 11 -> الابن 1101)
                // نضيف صفرين لزيادة المستوى (Standard Accounting)
                nextCode = parentAccount.code + "01";
            } else {
                // الحالة 2: يوجد إخوة (مثلاً 1105 -> التالي 1106)
                try {
                    long current = Long.parseLong(maxCode);
                    nextCode = String.valueOf(current + 1);

                    // الحفاظ على الأصفار البادئة إذا لزم الأمر (غالباً لا نحتاجها في Long)
                    // لكن للتأكد أن الطول متناسق
                    if (nextCode.length() < maxCode.length()) {
                        nextCode = maxCode.substring(0, maxCode.length() - nextCode.length()) + nextCode;
                    }
                } catch (NumberFormatException e) {
                    nextCode = maxCode + "1"; // احتياطي
                }
            }

            String finalCode = nextCode;
            new Handler(Looper.getMainLooper()).post(() -> listener.onCodeGenerated(finalCode));
        });
    }
}