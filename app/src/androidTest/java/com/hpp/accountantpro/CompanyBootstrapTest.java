package com.hpp.accountantpro;

import android.content.Context;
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
}
