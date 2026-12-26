package com.hpp.accountantpro.accounting;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudFunctionsClient;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.BalanceSnapshot;
import com.hpp.accountantpro.data.entities.FiscalYear;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * محرك إقفال السنة المالية المحلي والسحابي:
 * 1. يجمع لقطات أرصدة الحسابات النهائية (balance_snapshots) من قاعدة Room.
 * 2. يسجّل السنة المالية بحالة CLOSED محلياً داخل معاملة ذرّية.
 * 3. يستدعي Cloud Function (closeFiscalYear) لمزامنة الإقفال ولقطات الأرصدة سحابياً.
 */
public class YearClosingEngine {

    private static final String TAG = "YearClosingEngine";
    private final Context appContext;
    private final AppDatabase db;

    public interface ClosingCallback {
        void onSuccess(int year, int snapshotsCount, boolean cloudSynced);
        void onError(@NonNull String errorMessage);
    }

    public YearClosingEngine(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.db = AppDatabase.getDatabase(this.appContext);
    }

    public void closeFiscalYearAsync(int year,
                                     @Nullable String closingEntryId,
                                     @Nullable String closedByUserId,
                                     @NonNull ClosingCallback callback) {
        if (year < 2000 || year > 2100) {
            callback.onError("Invalid fiscal year: " + year);
            return;
        }
        AppExecutors.get().io().execute(() -> {
            try {
                final long now = System.currentTimeMillis();
                final List<Map<String, Object>> cloudSnapshots = new ArrayList<>();
                final List<BalanceSnapshot> localSnapshots = new ArrayList<>();

                db.runInTransaction(() -> {
                    FiscalYear existing = db.fiscalYearDao().getByYearSync(year);
                    if (existing != null && "CLOSED".equalsIgnoreCase(existing.status)) {
                        throw new IllegalStateException("Fiscal year " + year + " is already closed");
                    }

                    FiscalYear fy = existing != null ? existing : new FiscalYear();
                    fy.id = String.valueOf(year);
                    fy.year = year;
                    fy.status = "CLOSED";
                    fy.closingEntryId = closingEntryId;
                    fy.closedAt = now;
                    fy.closedBy = closedByUserId;
                    fy.updatedAt = now;
                    fy.isSynced = false;
                    db.fiscalYearDao().upsert(fy);

                    List<Account> accounts = db.accountDao().getAllAccountsFullSync();
                    if (accounts != null) {
                        for (Account a : accounts) {
                            if (a == null || a.id == null || !a.isLeaf) continue;
                            String snapId = year + "_" + a.id;
                            BalanceSnapshot snap = new BalanceSnapshot();
                            snap.id = snapId;
                            snap.fiscalYear = year;
                            snap.accountId = a.id;
                            snap.accountCode = a.code != null ? a.code : "";
                            snap.closingBalance = a.currentBalance;
                            snap.snapshotType = "YEAR_CLOSE";
                            snap.createdAt = now;
                            snap.isSynced = false;
                            localSnapshots.add(snap);

                            Map<String, Object> m = new HashMap<>();
                            m.put("id", snapId);
                            m.put("accountId", a.id);
                            m.put("accountCode", snap.accountCode);
                            m.put("closingBalance", a.currentBalance);
                            m.put("snapshotType", "YEAR_CLOSE");
                            cloudSnapshots.add(m);
                        }
                    }
                    if (!localSnapshots.isEmpty()) {
                        db.balanceSnapshotDao().upsertAll(localSnapshots);
                    }
                });

                PrefsManager prefs = PrefsManager.getInstance(appContext);
                String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
                String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");

                if ("GUEST".equals(authType) || companyId == null || companyId.trim().isEmpty()) {
                    callback.onSuccess(year, cloudSnapshots.size(), false);
                    return;
                }

                CloudFunctionsClient.closeFiscalYear(
                        companyId,
                        year,
                        closingEntryId,
                        cloudSnapshots,
                        new CloudFunctionsClient.Callback<Map<String, Object>>() {
                            @Override
                            public void onSuccess(@NonNull Map<String, Object> result) {
                                AppExecutors.get().io().execute(() -> {
                                    try {
                                        db.fiscalYearDao().markSyncedSync(String.valueOf(year));
                                        for (BalanceSnapshot s : localSnapshots) {
                                            db.balanceSnapshotDao().markSyncedSync(s.id);
                                        }
                                    } catch (Throwable ignored) {}
                                });
                                callback.onSuccess(year, cloudSnapshots.size(), true);
                            }

                            @Override
                            public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                                Log.w(TAG, "closeFiscalYear cloud sync pending [" + errorCode + "]: " + errorMessage);
                                callback.onSuccess(year, cloudSnapshots.size(), false);
                            }
                        }
                );
            } catch (Exception e) {
                Log.e(TAG, "closeFiscalYearAsync failed", e);
                callback.onError(e.getMessage() != null ? e.getMessage() : "Error closing fiscal year");
            }
        });
    }
}
