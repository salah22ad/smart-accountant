package com.hpp.accountantpro.accounting;

import android.content.Context;


import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudFunctionsClient;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.hpp.accountantpro.data.entities.BalanceSnapshot;
import com.hpp.accountantpro.data.entities.FiscalYear;
import com.hpp.accountantpro.utils.AppExecutors;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Freeze balances through December 31 only after the server confirms the same snapshot. */
public class YearClosingEngine {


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
        final String companyId=NotificationHelper.company(appContext);
        final String uid=NotificationHelper.uid();
        if(!NotificationHelper.active(appContext,companyId,uid)){
            callback.onError("Sign in before closing a fiscal year");
            return;
        }
        AppExecutors.get().io().execute(() -> {
            try {
                var zone=com.hpp.accountantpro.sync.PeriodLock.zone(appContext,companyId);
                long end=java.time.LocalDate.of(year+1,1,1).atStartOfDay(zone)
                        .toInstant().toEpochMilli();
                if(end>System.currentTimeMillis())throw new IllegalStateException("Year not finished");
                List<Map<String,Object>> payload=new ArrayList<>();
                List<BalanceSnapshot> local=new ArrayList<>();
                db.runInTransaction(()->{
                    if(db.reportsDao().annualGaps(0,end)!=0 || db.reportsDao().pendingUploads()!=0)
                        throw new IllegalStateException("Review journal gaps and pending uploads");
                    long net=0;
                    for(var account:db.journalDao().getTrialBalanceSync(0,end-1)){
                        long cents=java.math.BigDecimal.valueOf(account.totalDebit)
                                .subtract(java.math.BigDecimal.valueOf(account.totalCredit))
                                .movePointRight(2).setScale(0,java.math.RoundingMode.HALF_UP).longValueExact();
                        net=Math.addExact(net,cents);
                        BalanceSnapshot snap=new BalanceSnapshot();
                        snap.id=year+"_"+account.accountId;
                        snap.accountId=account.accountId;
                        snap.accountCode=account.accountCode==null?"":account.accountCode;
                        snap.fiscalYear=year;
                        snap.snapshotType="YEAR_CLOSE";
                        snap.closingBalance="CREDIT".equals(account.accountNature)?-(cents/100.0):cents/100.0;
                        snap.isSynced=true;
                        local.add(snap);
                        Map<String,Object> row=new HashMap<>();
                        row.put("id",snap.id);
                        row.put("accountId",snap.accountId);
                        row.put("accountCode",snap.accountCode);
                        row.put("closingBalance",snap.closingBalance);
                        row.put("snapshotType",snap.snapshotType);
                        payload.add(row);
                    }
                    if(net!=0 || local.isEmpty())throw new IllegalStateException("Review trial balance");
                });
                if(!NotificationHelper.active(appContext,companyId,uid))
                    throw new IllegalStateException("Session changed");
                CloudFunctionsClient.closeFiscalYear(companyId,year,zone.getId(),closingEntryId,payload,
                        new CloudFunctionsClient.Callback<Map<String,Object>>(){
                    @Override public void onError(@NonNull String message,@Nullable String code){
                        callback.onError(message);
                    }
                    @Override public void onSuccess(@NonNull Map<String,Object> result){
                        if(!Boolean.TRUE.equals(result.get("ok")) || !companyId.equals(result.get("companyId"))
                                || !(result.get("year") instanceof Number) || ((Number)result.get("year")).intValue()!=year
                                || !(result.get("snapshotsCount") instanceof Number)
                                || ((Number)result.get("snapshotsCount")).intValue()!=local.size()
                                || !(result.get("closedAt") instanceof Number) || !uid.equals(result.get("closedBy"))){
                            callback.onError("Invalid fiscal confirmation");
                            return;
                        }
                        AppExecutors.get().io().execute(()->{
                            try{
                                db.runInTransaction(()->{
                                    if(!NotificationHelper.active(appContext,companyId,uid))
                                        throw new IllegalStateException("Session changed");
                                    FiscalYear fy=db.fiscalYearDao().getByYearSync(year);
                                    if(fy==null)fy=new FiscalYear();
                                    fy.id=String.valueOf(year);
                                    fy.year=year;
                                    fy.status="CLOSED";
                                    fy.closedBy=uid;
                                    fy.closedAt=((Number)result.get("closedAt")).longValue();
                                    fy.updatedAt=fy.closedAt;
                                    fy.closingEntryId=closingEntryId;
                                    fy.isSynced=true;
                                    for(var snap:local)snap.createdAt=fy.closedAt;
                                    db.fiscalYearDao().upsert(fy);
                                    db.balanceSnapshotDao().upsertAll(local);
                                });
                            }catch(RuntimeException ex){
                                callback.onError("Server confirmed. Retry to restore local snapshots");
                                return;
                            }
                            callback.onSuccess(year,local.size(),true);
                        });
                    }
                });
            }catch(Exception ex){
                callback.onError(ex.getMessage()==null?"Fiscal review failed":ex.getMessage());
            }
        });
    }
}
