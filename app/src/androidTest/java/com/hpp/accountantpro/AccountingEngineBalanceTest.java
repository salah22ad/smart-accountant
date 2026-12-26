package com.hpp.accountantpro;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
//import com.hpp.accountantpro.data.model.InvoiceDetailItem;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * P2-7: اختبار توازن كل عملية في AccountingEngine (Jurnal Debit == Credit)
 * ومطابقة recalculateDerivedBalancesSync (فرق < 0.01).
 */
@RunWith(AndroidJUnit4.class)
public class AccountingEngineBalanceTest {

    private AppDatabase db;
    private AccountingEngine engine;
    private String boxId;

    @Before
    public void setUp() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = AppDatabase.getDatabase(ctx);
        db.clearAllTables();
        AppDatabase.initializeNewCompany(ctx, com.hpp.accountantpro.utils.CountryCurrencyResolver.getLocalFallbackSpec(ctx));
        engine = new AccountingEngine(ctx, db);

        // صندوق للاختبار
        Box b = new Box();
        b.name = "TEST_BOX";
        b.balance = 0.0;
        db.boxDao().insert(b);
        boxId = b.id;
    }

    @After
    public void tearDown() {
        db.clearAllTables();
    }

    @Test
    public void salesInvoice_cashCustomer_journalBalances() {
        InvoiceHeader h = new InvoiceHeader();
        h.partnerId = null; // عميل نقدي
        List<InvoiceDetailItem> items = new ArrayList<>();
        InvoiceDetailItem it = new InvoiceDetailItem();
        it.productId = null; // سيُعالج المحرك — بند خدمي مبسط
        it.quantity = 2.0;
        it.price = 50.0;
        it.total = 100.0;
        items.add(it);

        InvoiceHeader posted = engine.postSalesInvoiceSync(
                h, items, 100.0, boxId, 0.0, 0.0, null, null, "TEST");

        assertEquals(InvoiceStatus.POSTED.name(), posted.status);
        assertEquals(100.0, posted.netAmount, 0.01);

        // 1) توازن القيد
        List<com.hpp.accountantpro.data.entities.JournalEntryLine> lines =
                db.journalDao().getLinesByEntryIdSync(posted.id);
        double debits = 0, credits = 0;
        for (com.hpp.accountantpro.data.entities.JournalEntryLine l : lines) {
            debits += l.debit; credits += l.credit;
        }
        assertEquals("القيد غير متوازن!", debits, credits, 0.01);

        // 2) مطابقة الأرصدة المشتقة (فرق < 0.01)
        engine.recalculateDerivedBalancesSync();
        Double boxBal = db.boxDao().getBoxByIdSync(boxId).balance;
        assertTrue("رصيد الصندوق غير مطابق!", boxBal != null
                && Math.abs(boxBal - 100.0) < 0.01);
    }
}
