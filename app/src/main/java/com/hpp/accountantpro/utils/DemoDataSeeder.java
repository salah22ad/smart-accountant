package com.hpp.accountantpro.utils;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import java.util.List;

/**
 * يزرع بيانات تجريبية متكاملة (أصناف + عميل + مورد + فاتورة مبيعات مرحّلة بقيد مزدوج + سند قبض)
 * ويوفر مسحاً آمناً بالكامل يعيد النظام إلى حالة نظيفة مع إبقاء إعدادات النشاط والعملة ودليل الحسابات.
 */
public class DemoDataSeeder {

    public static void seedDemoDataSync(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        AppDatabase db = AppDatabase.getDatabase(appCtx);
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        AccountingEngine engine = new AccountingEngine(appCtx, db);

        db.runInTransaction(() -> {
            // لا تكرر الزرع إذا كانت هناك أصناف موجودة بالفعل
            List<Product> existingProducts = db.productDao().getAllProductsSync();
            if (existingProducts != null && !existingProducts.isEmpty()) {
                prefs.saveBoolean(PrefsManager.KEY_IS_DEMO_MODE, true);
                return;
            }

            // 1. التأكد من وجود المخزن والصندوق
            List<Store> stores = db.storeDao().getAllStoresSync();
            Store mainStore;
            if (stores == null || stores.isEmpty()) {
                mainStore = new Store();
                mainStore.name = appCtx.getString(R.string.seed_main_store_name);
                mainStore.location = appCtx.getString(R.string.seed_main_store_location);
                db.storeDao().insert(mainStore);
            } else {
                mainStore = stores.get(0);
            }

            List<Box> boxes = db.boxDao().getAllActiveBoxesSync();
            String mainBoxId = (boxes != null && !boxes.isEmpty()) ? boxes.get(0).id : null;

            User owner = db.userDao().getFirstSuperAdminSync();
            String ownerId = owner != null ? owner.id : null;
            String ownerName = owner != null ? owner.fullName : "Owner";

            // 2. إنشاء عميل ومورد مع حساباتهما في شجرة الحسابات
            Partner customer = createPartnerWithAccountSync(db, appCtx.getString(R.string.demo_customer_name), "770123456", "CUSTOMER");
            createPartnerWithAccountSync(db, appCtx.getString(R.string.demo_supplier_name), "770654321", "SUPPLIER");

            // 3. إضافة 3 أصناف تجريبية برصيد افتتاحي
            String unit = appCtx.getString(R.string.demo_unit_piece);
            String cat = appCtx.getString(R.string.demo_cat_general);

            Product p1 = insertDemoProduct(db, engine, mainStore.id, appCtx.getString(R.string.demo_prod_1), "6291001001", 25.0, 35.0, 32.0, 40.0, 5.0, unit, cat, ownerId);
            Product p2 = insertDemoProduct(db, engine, mainStore.id, appCtx.getString(R.string.demo_prod_2), "6291001002", 18.0, 26.0, 24.0, 25.0, 5.0, unit, cat, ownerId);
            insertDemoProduct(db, engine, mainStore.id, appCtx.getString(R.string.demo_prod_3), "6291001003", 12.0, 18.0, 16.0, 4.0, 5.0, unit, cat, ownerId);

            // 4. إنشاء وترحيل فاتورة مبيعات تجريبية بقيد مزدوج حقيقي
            InvoiceHeader inv = new InvoiceHeader();
            inv.type = InvoiceType.SALES.name();
            inv.status = InvoiceStatus.DRAFT.name();
            inv.paymentType = "CREDIT";
            inv.invoiceNumber = "DEMO-0001";
            inv.date = System.currentTimeMillis();
            inv.partnerId = customer.id;
            inv.boxId = mainBoxId;
            inv.userId = ownerId;
            db.invoiceDao().insertHeader(inv);

            InvoiceDetail d1 = new InvoiceDetail();
            d1.invoiceId = inv.id;
            d1.productId = p1.id;
            d1.storeId = mainStore.id;
            d1.quantity = 4.0;
            d1.price = p1.sellPriceRetail;
            d1.costPrice = p1.costPrice;
            d1.total = d1.quantity * d1.price;
            d1.unitName = unit;
            db.invoiceDao().insertDetail(d1);

            InvoiceDetail d2 = new InvoiceDetail();
            d2.invoiceId = inv.id;
            d2.productId = p2.id;
            d2.storeId = mainStore.id;
            d2.quantity = 2.0;
            d2.price = p2.sellPriceRetail;
            d2.costPrice = p2.costPrice;
            d2.total = d2.quantity * d2.price;
            d2.unitName = unit;
            db.invoiceDao().insertDetail(d2);

            db.invoiceDao().updateInvoiceTotal(inv.id);
            List<InvoiceDetailItem> items = db.invoiceDao().getInvoiceDetailsSync(inv.id);

            double partialPaid = 120.0;
            engine.postSalesInvoiceSync(inv, items, partialPaid, mainBoxId, partialPaid, 1.0,
                    prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, ""),
                    appCtx.getString(R.string.demo_voucher_note), ownerName);

            prefs.saveBoolean(PrefsManager.KEY_IS_DEMO_MODE, true);
        });
    }

    public static void clearDemoDataSync(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        AppDatabase db = AppDatabase.getDatabase(appCtx);
        PrefsManager prefs = PrefsManager.getInstance(appCtx);

        db.runInTransaction(() -> {
            SupportSQLiteDatabase sdb = db.getOpenHelper().getWritableDatabase();
            sdb.execSQL("DELETE FROM `journal_entry_lines`");
            sdb.execSQL("DELETE FROM `journal_entries`");
            sdb.execSQL("DELETE FROM `stock_movements`");
            sdb.execSQL("DELETE FROM `invoice_details`");
            sdb.execSQL("DELETE FROM `vouchers`");
            sdb.execSQL("DELETE FROM `invoice_headers`");
            sdb.execSQL("DELETE FROM `stock_balances`");
            sdb.execSQL("DELETE FROM `product_units`");
            sdb.execSQL("DELETE FROM `products`");
            sdb.execSQL("DELETE FROM `partners`");
            sdb.execSQL("DELETE FROM `document_sequences`");
            sdb.execSQL("DELETE FROM `audit_logs`");
            sdb.execSQL("DELETE FROM `accounts` WHERE (`code` LIKE '1103%' AND `code` != '1103') OR (`code` LIKE '2101%' AND `code` != '2101')");
            sdb.execSQL("UPDATE `accounts` SET `current_balance` = 0.0");
            sdb.execSQL("UPDATE `boxes` SET `balance` = 0.0");
            prefs.saveBoolean(PrefsManager.KEY_IS_DEMO_MODE, false);
        });
    }

    private static Partner createPartnerWithAccountSync(AppDatabase db, String name, String phone, String type) {
        AccountDao accountDao = db.accountDao();
        String parentCode = "SUPPLIER".equals(type) ? AccountConstants.CODE_SUPPLIERS : AccountConstants.CODE_CUSTOMERS;
        Account parent = accountDao.getAccountByCodeSync(parentCode);

        Partner partner = new Partner();
        partner.name = name;
        partner.phone = phone;
        partner.type = type;
        partner.currentBalance = 0.0;

        if (parent != null) {
            String maxCode = accountDao.getMaxCodeInParent(parent.id);
            String nextCode = (maxCode == null) ? parent.code + "001" : String.valueOf(Long.parseLong(maxCode) + 1);
            Account acc = new Account();
            acc.name = name;
            acc.code = nextCode;
            acc.parentId = parent.id;
            acc.type = parent.type;
            acc.nature = parent.nature;
            acc.level = parent.level + 1;
            acc.isLeaf = true;
            acc.isActive = true;
            acc.currentBalance = 0.0;
            accountDao.insert(acc);
            partner.accountId = acc.id;
        }
        db.partnerDao().insert(partner);
        return partner;
    }

    private static Product insertDemoProduct(AppDatabase db, AccountingEngine engine, String storeId,
                                             String name, String barcode, double cost, double retail, double wholesale,
                                             double openingQty, double minAlert, String unit, String category, String userId) {
        Product p = new Product();
        p.name = name;
        p.barcode = barcode;
        p.costPrice = cost;
        p.sellPriceRetail = retail;
        p.sellPriceWholesale = wholesale;
        p.unitName = unit;
        p.categoryName = category;
        p.type = "GOODS";
        p.minStockAlert = minAlert;
        p.defaultStoreId = storeId;
        db.productDao().insert(p);

        StockBalance sb = new StockBalance(p.id, storeId, openingQty);
        db.stockDao().insert(sb);
        engine.recordOpeningStockSync(p.id, storeId, openingQty, cost, userId);
        return p;
    }
}
