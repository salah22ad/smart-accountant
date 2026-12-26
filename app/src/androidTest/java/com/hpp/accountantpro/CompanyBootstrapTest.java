package com.hpp.accountantpro;

import android.content.Context;
import com.hpp.accountantpro.accounting.ShiftAccountingHelper;
import com.hpp.accountantpro.utils.DrawerPolicy;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.entities.CashShift;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CompanyBootstrapTest {
    @Test public void restoreDoesNotSeedAndCreationIsIdempotent() {
        Context ctx = ApplicationProvider.getApplicationContext();
        AppDatabase db = AppDatabase.getDatabase(ctx);
        db.clearAllTables();
        try {
            var spec = new CountryCurrencyResolver.CurrencySpec("دولار","Dollar","USD","USD","$",false);
            CountryCurrencyResolver.saveCurrencyPreferences(ctx,spec);
            assertEquals(0,db.accountDao().getCount());
            assertTrue(db.currencyDao().getAllCurrenciesSync().isEmpty());
            assertTrue(db.boxDao().getAllBoxesSync().isEmpty());
            assertTrue(db.storeDao().getAllStoresSync().isEmpty());
            AppDatabase.initializeNewCompany(ctx,spec);
            int accounts = db.accountDao().getCount();
            assertTrue(accounts > 0);
            AppDatabase.initializeNewCompany(ctx,spec);
            assertEquals(accounts,db.accountDao().getCount());
            assertEquals(1,db.currencyDao().getAllCurrenciesSync().size());
            assertEquals(1,db.boxDao().getAllBoxesSync().size());
            assertEquals(1,db.storeDao().getAllStoresSync().size());
            assertEquals(DeviceInfoHelper.getOrCreateDefaultWarehouseId(ctx),db.storeDao().getDefaultStoreSync().id);
            assertEquals(db.currencyDao().getBaseCurrencySync().id,db.boxDao().getBoxByIdSync("box_main").currencyId);
        } finally {
            db.clearAllTables();
        }
    }

    @Test public void floatIsTransferredOnceAndReturnedOnClose() {
        Context ctx = ApplicationProvider.getApplicationContext();
        AppDatabase db = AppDatabase.getDatabase(ctx);
        db.clearAllTables();
        try {
            AppDatabase.initializeNewCompany(ctx,CountryCurrencyResolver.getLocalFallbackSpec(ctx));
            User user = new User();
            user.fullName = "Staff";
            RoleManager.applyTemplate(user,"CASHIER");
            DrawerPolicy.provision(db,user);
            db.boxDao().setBoxBalanceSync("box_main",7000);
            CashShift shift = new CashShift();
            shift.userId = user.id;
            shift.boxId = user.defaultBoxId;
            shift.openedAt = System.currentTimeMillis();
            shift.openingBalance = 5000;
            db.runInTransaction(() -> {
                ShiftAccountingHelper.receiveOpeningFloat(db,shift,user,true);
                ShiftAccountingHelper.receiveOpeningFloat(db,shift,user,true);
                db.shiftDao().insert(shift);
            });
            assertEquals(1,db.journalDao().getEntriesByReferenceTypeSync("SHIFT_FLOAT").size());
            assertEquals(2000,db.boxDao().getBoxByIdSync("box_main").balance,0.01);
            assertEquals(5000,db.boxDao().getBoxByIdSync(shift.boxId).balance,0.01);
            ShiftAccountingHelper.closeShiftWithSettlementSync(db,shift,user,5000,"");
            assertEquals(7000,db.boxDao().getBoxByIdSync("box_main").balance,0.01);
            assertEquals(0,db.boxDao().getBoxByIdSync(shift.boxId).balance,0.01);
        } finally {
            db.clearAllTables();
        }
    }
}
