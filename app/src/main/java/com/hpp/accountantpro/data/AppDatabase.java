package com.hpp.accountantpro.data;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.dao.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(entities = {
        User.class,
    com.hpp.accountantpro.data.entities.FiscalYear.class,
    com.hpp.accountantpro.data.entities.BalanceSnapshot.class,
        Account.class,
        Partner.class,
        Product.class,
        Store.class,
        StockBalance.class,
        InvoiceHeader.class,
        InvoiceDetail.class,
        Voucher.class,
        Box.class,
        Currency.class,
        AppNotification.class,
        AuditLog.class,
        JournalEntry.class,
        JournalEntryLine.class,
        StockMovement.class,
        DocumentSequence.class,
        ProductUnit.class,
        Employee.class,
        CashShift.class,
        com.hpp.accountantpro.data.entities.FixedAssetCategory.class
}, version = 24, exportSchema = true)
public abstract class AppDatabase extends RoomDatabase {

    public abstract UserDao userDao();
    public abstract com.hpp.accountantpro.data.dao.FiscalYearDao fiscalYearDao();
    public abstract com.hpp.accountantpro.data.dao.BalanceSnapshotDao balanceSnapshotDao();
    public abstract AccountDao accountDao();
    public abstract ProductDao productDao();
    public abstract InvoiceDao invoiceDao();
    public abstract VoucherDao voucherDao();
    public abstract StockDao stockDao();
    public abstract ReportsDao reportsDao();
    public abstract PartnerDao partnerDao();
    public abstract DashboardDao dashboardDao();
    public abstract BoxDao boxDao();
    public abstract CurrencyDao currencyDao();
    public abstract StoreDao storeDao();
    public abstract NotificationDao notificationDao();
    public abstract AuditLogDao auditLogDao();
    public abstract JournalDao journalDao();
    public abstract StockMovementDao stockMovementDao();
    public abstract SequenceDao sequenceDao();
    public abstract ProductUnitDao productUnitDao();
    public abstract EmployeeDao employeeDao();
    public abstract ShiftDao shiftDao();

    private static volatile AppDatabase INSTANCE;

    private static final int NUMBER_OF_THREADS = 4;
    public static final ExecutorService databaseWriteExecutor = Executors.newFixedThreadPool(NUMBER_OF_THREADS);

    /**
     * ترقية آمنة من الإصدار 1 إلى الإصدار 2 دون فقدان بيانات المستخدم.
     * تضيف جداول القيود المزدوجة وحركات المخزون والترقيم التسلسلي وتربط الصناديق غير المربوطة بحساب 1101.
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (" +
                    "`entry_number` TEXT, " +
                    "`entry_date` INTEGER NOT NULL, " +
                    "`reference_type` TEXT, " +
                    "`reference_id` TEXT, " +
                    "`description` TEXT, " +
                    "`total_debit` REAL NOT NULL, " +
                    "`total_credit` REAL NOT NULL, " +
                    "`status` TEXT, " +
                    "`reversed_by_entry_id` TEXT, " +
                    "`user_id` TEXT, " +
                    "`fiscal_year` INTEGER NOT NULL, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_journal_entries_entry_number` ON `journal_entries` (`entry_number`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_entry_date` ON `journal_entries` (`entry_date`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_reference_id` ON `journal_entries` (`reference_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entry_lines` (" +
                    "`journal_entry_id` TEXT NOT NULL, " +
                    "`account_id` TEXT NOT NULL, " +
                    "`partner_id` TEXT, " +
                    "`description` TEXT, " +
                    "`debit` REAL NOT NULL, " +
                    "`credit` REAL NOT NULL, " +
                    "`currency_id` TEXT, " +
                    "`exchange_rate` REAL NOT NULL, " +
                    "`foreign_amount` REAL NOT NULL, " +
                    "`line_order` INTEGER NOT NULL, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`journal_entry_id`) REFERENCES `journal_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entry_lines_journal_entry_id` ON `journal_entry_lines` (`journal_entry_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entry_lines_account_id` ON `journal_entry_lines` (`account_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entry_lines_partner_id` ON `journal_entry_lines` (`partner_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `stock_movements` (" +
                    "`movement_date` INTEGER NOT NULL, " +
                    "`product_id` TEXT NOT NULL, " +
                    "`store_id` TEXT NOT NULL, " +
                    "`movement_type` TEXT, " +
                    "`quantity_in` REAL NOT NULL, " +
                    "`quantity_out` REAL NOT NULL, " +
                    "`unit_cost` REAL NOT NULL, " +
                    "`balance_after` REAL NOT NULL, " +
                    "`reference_type` TEXT, " +
                    "`reference_id` TEXT, " +
                    "`notes` TEXT, " +
                    "`user_id` TEXT, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`store_id`) REFERENCES `stores`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_product_id` ON `stock_movements` (`product_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_store_id` ON `stock_movements` (`store_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_movement_date` ON `stock_movements` (`movement_date`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_reference_id` ON `stock_movements` (`reference_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `document_sequences` (" +
                    "`doc_type` TEXT NOT NULL, " +
                    "`fiscal_year` INTEGER NOT NULL, " +
                    "`prefix` TEXT, " +
                    "`last_number` INTEGER NOT NULL, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_document_sequences_doc_type_fiscal_year` ON `document_sequences` (`doc_type`, `fiscal_year`)");

            // ربط أي صندوق قائم غير مربوط بحساب النقدية 1101
            db.execSQL("UPDATE `boxes` SET `account_id` = (SELECT `id` FROM `accounts` WHERE `code` = '1101' LIMIT 1) WHERE `account_id` IS NULL");
        }
    };


    /**
     * ترقية آمنة من الإصدار 2 إلى الإصدار 3: إضافة حقول الضوابط التشغيلية وصلاحيات RBAC المتقدمة للموظفين.
     */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `users` ADD COLUMN `phone` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `email` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `role_code` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `default_box_id` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `default_store_id` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `max_discount_percent` REAL NOT NULL DEFAULT 0.0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_pos_view_others` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_pur_return` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_fin_transfer` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_fin_close_shift` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_acc_chart` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_acc_journal` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_rep_export` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `perm_admin_backup` INTEGER NOT NULL DEFAULT 0");

            db.execSQL("UPDATE `users` SET `role_code` = 'ADMIN', `max_discount_percent` = 100.0, " +
                    "`perm_pos_view_others` = 1, `perm_pur_return` = 1, `perm_fin_transfer` = 1, " +
                    "`perm_fin_close_shift` = 1, `perm_acc_chart` = 1, `perm_acc_journal` = 1, " +
                    "`perm_rep_export` = 1, `perm_admin_backup` = 1 WHERE `is_super_admin` = 1");
        }
    };

    /**
     * ترقية آمنة من الإصدار 3 إلى الإصدار 4: دعم وحدات التعبئة المتعددة (product_units) ومعامل التحويل بسطور الفواتير.
     */
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `product_units` (" +
                    "`product_id` TEXT NOT NULL, " +
                    "`unit_name` TEXT NOT NULL, " +
                    "`conversion_factor` REAL NOT NULL, " +
                    "`barcode` TEXT, " +
                    "`sell_price_retail` REAL NOT NULL, " +
                    "`sell_price_wholesale` REAL NOT NULL, " +
                    "`cost_price` REAL NOT NULL, " +
                    "`is_default_purchase` INTEGER NOT NULL, " +
                    "`sort_order` INTEGER NOT NULL, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_units_product_id` ON `product_units` (`product_id`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_product_units_barcode` ON `product_units` (`barcode`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_product_units_product_id_unit_name` ON `product_units` (`product_id`, `unit_name`)");

            db.execSQL("ALTER TABLE `invoice_details` ADD COLUMN `unit_id` TEXT");
            db.execSQL("ALTER TABLE `invoice_details` ADD COLUMN `conversion_factor` REAL NOT NULL DEFAULT 1.0");
        }
    };

    /**
     * ترقية آمنة من الإصدار 4 إلى الإصدار 5:
     * - إضافة max_devices للمستخدمين (الافتراضي 1 وتوسعته محصورة بلوحة الإدارة السحابية).
     * - إضافة image_media_id و image_hash للأصناف لربطها بمحرك الصور والمزامنة السحابية.
     */
    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `users` ADD COLUMN `max_devices` INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE `products` ADD COLUMN `image_media_id` TEXT");
            db.execSQL("ALTER TABLE `products` ADD COLUMN `image_hash` TEXT");
        }
    };

    /**
     * ترقية موحّدة من الإصدار 5 إلى الإصدار 6 (حزمة الهيكلة النهائية F.1-F.4):
     * - إضافة is_system لحماية الحسابات الأساسية في دليل الحسابات.
     * - إضافة subunit_name لجدول العملات (الفكة: فلس/سنت/هللة).
     * - إضافة job_description و employee_id لجدول المستخدمين وإنشاء جدول employees المربوط بالأستاذ العام.
     */
    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `is_system` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE `accounts` SET `is_system` = 1 WHERE `code` IN (" +
                    "'1','11','1101','1102','1103','1104','12','1201'," +
                    "'2','21','2101','2102','2103'," +
                    "'3','3101'," +
                    "'4','4101','4102','4103','4104','4201'," +
                    "'5','5101','5102','52','5201','5202','5203','5206')");
            db.execSQL("ALTER TABLE `currencies` ADD COLUMN `subunit_name` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `job_description` TEXT");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `employee_id` TEXT");
            db.execSQL("CREATE TABLE IF NOT EXISTS `employees` (" +
                    "`full_name` TEXT, " +
                    "`phone` TEXT, " +
                    "`email` TEXT, " +
                    "`job_title` TEXT, " +
                    "`job_description` TEXT, " +
                    "`base_salary` REAL NOT NULL, " +
                    "`hire_date` INTEGER NOT NULL, " +
                    "`account_id` TEXT, " +
                    "`current_balance` REAL NOT NULL, " +
                    "`is_active` INTEGER NOT NULL, " +
                    "`notes` TEXT, " +
                    "`id` TEXT NOT NULL, " +
                    "`created_at` INTEGER, " +
                    "`updated_at` INTEGER, " +
                    "`is_synced` INTEGER NOT NULL, " +
                    "`is_deleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_employees_phone` ON `employees` (`phone`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_employees_account_id` ON `employees` (`account_id`)");
        }
    };

    /**
     * P1-1 development reset gate. No historical journal lines or chart rows are
     * rewritten here. Existing v6 development installs must be cleared explicitly
     * before upgrading; production migration requires separately approved reclass.
     */
    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            throw new IllegalStateException("P1-1 development reset: clear app data (or uninstall) before opening Room v7. This migration never deletes or rewrites ledger data.");
        }
    };

    
    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `users` ADD COLUMN `employee_code` TEXT");
            db.execSQL("ALTER TABLE `document_sequences` ADD COLUMN `employee_code` TEXT NOT NULL DEFAULT 'MAN'");
            db.execSQL("DROP INDEX IF EXISTS `index_document_sequences_doc_type_fiscal_year`");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_document_sequences_doc_type_employee_code_fiscal_year` ON `document_sequences` (`doc_type`, `employee_code`, `fiscal_year`)");
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `code_status` TEXT DEFAULT 'CONFIRMED'");
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `requested_code` TEXT");
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `code_confirmed_at` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `created_by_code` TEXT");
            db.execSQL("CREATE TABLE IF NOT EXISTS `fiscal_years` (`id` TEXT NOT NULL, `year` INTEGER NOT NULL, `status` TEXT, `closing_entry_id` TEXT, `closed_at` INTEGER NOT NULL DEFAULT 0, `closed_by` TEXT, `is_synced` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
            db.execSQL("CREATE TABLE IF NOT EXISTS `balance_snapshots` (`id` TEXT NOT NULL, `fiscal_year` INTEGER NOT NULL, `account_id` TEXT, `account_code` TEXT, `closing_balance` REAL NOT NULL DEFAULT 0.0, `snapshot_type` TEXT, `created_at` INTEGER NOT NULL DEFAULT 0, `is_synced` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))");
        }
    };

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `products` ADD COLUMN `min_stock_alert_unit_id` TEXT");
        }
    };

    public static final Migration MIGRATION_17_18 = new Migration(17, 18) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE users ADD COLUMN member_company TEXT");
            db.execSQL("ALTER TABLE users ADD COLUMN member_request TEXT");
            db.execSQL("ALTER TABLE users ADD COLUMN member_error TEXT");
            db.execSQL("ALTER TABLE users ADD COLUMN member_bells TEXT");
        }
    };

    public static final Migration MIGRATION_16_17 = new Migration(16, 17) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE invoice_details ADD COLUMN lot_code TEXT");
            db.execSQL("ALTER TABLE invoice_details ADD COLUMN lot_expiry TEXT");
        }
    };

    public static final Migration MIGRATION_15_16 = new Migration(15, 16) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE partners ADD COLUMN wholesale INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_14_15 = new Migration(14, 15) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE invoice_headers ADD COLUMN installment_count INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE invoice_headers ADD COLUMN financed_cents INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_13_14 = new Migration(13, 14) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE invoice_headers ADD COLUMN due_date INTEGER");
        }
    };

    public static final Migration MIGRATION_12_13 = new Migration(12, 13) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE users ADD COLUMN employee_account_id TEXT");
        }
    };

    public static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE INDEX IF NOT EXISTS index_invoice_headers_shift_id ON invoice_headers(shift_id)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_vouchers_shift_id ON vouchers(shift_id)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_shift_id ON stock_movements(shift_id)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_reference_type_reference_id ON journal_entries(reference_type,reference_id)");
        }
    };

    public static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE invoice_headers ADD COLUMN shift_id TEXT");
            db.execSQL("ALTER TABLE vouchers ADD COLUMN shift_id TEXT");
            db.execSQL("ALTER TABLE stock_movements ADD COLUMN shift_id TEXT");
        }
    };

    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `users` ADD COLUMN `require_shift_opening` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `users` ADD COLUMN `use_transit_account_on_shift_close` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE `users` SET `require_shift_opening` = 1 WHERE `role_code` = 'CASHIER'");
            db.execSQL("CREATE TABLE IF NOT EXISTS `cash_shifts` (" +
                    "`id` TEXT NOT NULL, " +
                    "`shift_number` TEXT, " +
                    "`user_id` TEXT, " +
                    "`user_name` TEXT, " +
                    "`box_id` TEXT, " +
                    "`opening_balance` REAL NOT NULL DEFAULT 0.0, " +
                    "`expected_closing_balance` REAL NOT NULL DEFAULT 0.0, " +
                    "`actual_closing_balance` REAL NOT NULL DEFAULT 0.0, " +
                    "`variance` REAL NOT NULL DEFAULT 0.0, " +
                    "`transit_amount` REAL NOT NULL DEFAULT 0.0, " +
                    "`status` TEXT NOT NULL DEFAULT 'OPEN', " +
                    "`opened_at` INTEGER NOT NULL DEFAULT 0, " +
                    "`closed_at` INTEGER, " +
                    "`approved_by` TEXT, " +
                    "`approved_at` INTEGER, " +
                    "`notes` TEXT, " +
                    "`is_synced` INTEGER NOT NULL DEFAULT 0, " +
                    "`updated_at` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_shifts_user_id_status` ON `cash_shifts` (`user_id`, `status`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cash_shifts_box_id_status` ON `cash_shifts` (`box_id`, `status`)");
        }
    };

    public static AppDatabase getDatabase(final Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                                    AppDatabase.class, "accountant_pro_db")
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    // A new Room file can be a restored company or an employee's first login.
    // Only the company creation wizard may initialize business records.
    public static void initializeNewCompany(Context context,
            com.hpp.accountantpro.utils.CountryCurrencyResolver.CurrencySpec currency) {
        Context app = context.getApplicationContext();
        AppDatabase db = getDatabase(app);
        db.runInTransaction(() -> {
            if (db.accountDao().getCount() != 0) return;
            com.hpp.accountantpro.utils.CountryCurrencyResolver.applyBaseCurrencySync(app, currency);
            seedInitialData(app);
            ensureSystemAccountsAndBoxLink(app);
            ensureRank4HierarchyAndReconcile(db);
            com.hpp.accountantpro.utils.AssetCategorySeeder.seedSync(app,db);
        });
    }

    private static void seedInitialData(Context appContext) {
        if (INSTANCE == null) return;
        INSTANCE.runInTransaction(() -> {
        // 1. يتم إنشاء حساب المالك/المدير الوحيد عند تسجيل الدخول الأول في LoginActivity لمنع تكرار حساب admin

        // 2. شجرة الحسابات القياسية أولاً لربط الصناديق بها مباشرة
        AccountDao accountDao = INSTANCE.accountDao();
        Account cashBoxesAccount = null;
        if (accountDao.getCount() == 0) {
            // 1. الأصول
            Account assets = new Account(appContext.getString(R.string.seed_acc_assets), AccountConstants.CODE_ASSETS, AccountType.ASSET.name(), AccountNature.DEBIT.name(), 1, false, null);
            accountDao.insert(assets);

            Account currentAssets = new Account(appContext.getString(R.string.seed_acc_current_assets), "11", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
            accountDao.insert(currentAssets);

            Account cashBoxesGroup = new Account(appContext.getString(R.string.seed_acc_cash_boxes), AccountConstants.CODE_CASH_BOXES, AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id);
            accountDao.insert(cashBoxesGroup);
            cashBoxesAccount = new Account(appContext.getString(R.string.seed_main_box_name), AccountConstants.CODE_CASH_BOXES + "01", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 4, true, cashBoxesGroup.id);
            cashBoxesAccount.isSystem = cashBoxesGroup.isSystem;
            accountDao.insert(cashBoxesAccount);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_banks), AccountConstants.CODE_BANKS, AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_customers), AccountConstants.CODE_CUSTOMERS, AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id));
            Account inventoryGroup = new Account(appContext.getString(R.string.seed_acc_inventory), AccountConstants.CODE_INVENTORY, AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id);
            accountDao.insert(inventoryGroup);
            Account mainStoreInventory = new Account(appContext.getString(R.string.seed_main_store_name), AccountConstants.CODE_INVENTORY + "01", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 4, true, inventoryGroup.id);
            mainStoreInventory.isSystem = inventoryGroup.isSystem;
            accountDao.insert(mainStoreInventory);

            Account fixedAssets = new Account(appContext.getString(R.string.seed_acc_fixed_assets), "12", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
            accountDao.insert(fixedAssets);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_equipment), "1201", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, fixedAssets.id));

            // 2. الخصوم
            Account liabilities = new Account(appContext.getString(R.string.seed_acc_liabilities), AccountConstants.CODE_LIABILITIES, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 1, false, null);
            accountDao.insert(liabilities);

            Account currentLiab = new Account(appContext.getString(R.string.seed_acc_current_liabilities), "21", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 2, false, liabilities.id);
            accountDao.insert(currentLiab);

            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_suppliers), AccountConstants.CODE_SUPPLIERS, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, false, currentLiab.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_vat_output), AccountConstants.CODE_VAT_OUTPUT, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, true, currentLiab.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_employees), AccountConstants.CODE_EMPLOYEES, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, false, currentLiab.id));

            // 3. حقوق الملكية
            Account equity = new Account(appContext.getString(R.string.seed_acc_equity), AccountConstants.CODE_EQUITY, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 1, false, null);
            accountDao.insert(equity);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_capital), AccountConstants.CODE_CAPITAL, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_opening_offset), AccountConstants.CODE_OPENING_OFFSET, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));

            // 4. الإيرادات
            Account revenue = new Account(appContext.getString(R.string.seed_acc_revenue), AccountConstants.CODE_REVENUE, AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 1, false, null);
            accountDao.insert(revenue);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_revenue), AccountConstants.CODE_SALES_REVENUE, AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_service_revenue), AccountConstants.CODE_SERVICE_REVENUE, AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_returns), AccountConstants.CODE_SALES_RETURNS, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_discount), AccountConstants.CODE_SALES_DISCOUNT, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cash_surplus), AccountConstants.CODE_CASH_SURPLUS, AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));

            // 5. المصروفات
            Account expenses = new Account(appContext.getString(R.string.seed_acc_expenses), AccountConstants.CODE_EXPENSES, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 1, false, null);
            accountDao.insert(expenses);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cogs), AccountConstants.CODE_COGS, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, expenses.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_inventory_adjustments), AccountConstants.CODE_INVENTORY_ADJUSTMENTS, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, expenses.id));

            Account adminExp = new Account(appContext.getString(R.string.seed_acc_admin_expenses), "52", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 2, false, expenses.id);
            accountDao.insert(adminExp);
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_salaries), "5201", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_rent), "5202", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_utilities), "5203", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_transport), "5204", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_maintenance), "5205", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cash_shortage), AccountConstants.CODE_CASH_SHORTAGE, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
        } else {
            cashBoxesAccount = accountDao.getAccountByCodeSync(AccountConstants.CODE_CASH_BOXES + "01");
            if (cashBoxesAccount == null) cashBoxesAccount = accountDao.getAccountByCodeSync(AccountConstants.CODE_CASH_BOXES);
        }

        // 3. العملة الأساسية
        CurrencyDao currencyDao = INSTANCE.currencyDao();
        Currency currency = currencyDao.getBaseCurrencySync();
        if (currency == null) {
            currency = new Currency();
            currency.id = "cur_base";
            currency.name = appContext.getString(R.string.seed_currency_name);
            currency.code = "YER";
            currency.symbol = com.hpp.accountantpro.utils.CurrencySubunitHelper.RIAL_UNICODE_SYMBOL;
            currency.subunitName = appContext.getString(R.string.subunit_fils);
            currency.exchangeRate = 1.0;
            currency.isBaseCurrency = true;
            currencyDao.insert(currency);
        }

        // 4. المخزن الرئيسي
        StoreDao storeDao = INSTANCE.storeDao();
        if (storeDao.getAllStoresSync().isEmpty()) {
            Store mainStore = new Store();
            mainStore.id = com.hpp.accountantpro.utils.DeviceInfoHelper.getOrCreateDefaultWarehouseId(appContext);
            mainStore.name = appContext.getString(R.string.seed_main_store_name);
            mainStore.location = appContext.getString(R.string.seed_main_store_location);
            storeDao.insert(mainStore);
        }

        // 5. الصندوق الرئيسي مربوطاً بحساب النقدية 1101
        BoxDao boxDao = INSTANCE.boxDao();
        if (boxDao.getAllBoxesSync().isEmpty()) {
            Box mainBox = new Box();
            mainBox.id = "box_main";
            mainBox.name = appContext.getString(R.string.seed_main_box_name);
            mainBox.currencyId = currency.id;
            mainBox.accountId = cashBoxesAccount != null ? cashBoxesAccount.id : null;
            mainBox.balance = 0.0;
            boxDao.insert(mainBox);
        }
            });
    }

    /**
     * يضمن وجود الحسابات القياسية المضافة في الإصدار 2 حتى لقواعد البيانات المُرقّاة من الإصدار 1.
     */
    /**
     * يضمن وجود حسابات تشغيلية من الرتبة الرابعة (isLeaf = true) تحت الحسابات التجميعية
     * ويرقّي الحركات التاريخية المرتبطة بحسابات الرتبة الثالثة إلى فروع الرتبة الرابعة دون فقدان أي بيانات.
     */
    public static void ensureRank4HierarchyAndReconcile(AppDatabase db) {
        if (db == null) return;
        db.runInTransaction(() -> {
            AccountDao accDao = db.accountDao();
            String[] groupCodes = {
                com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES,
                com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY,
                "1201",
                com.hpp.accountantpro.utils.AccountConstants.CODE_VAT_OUTPUT,
                com.hpp.accountantpro.utils.AccountConstants.CODE_CAPITAL,
                com.hpp.accountantpro.utils.AccountConstants.CODE_OPENING_OFFSET,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_REVENUE,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SERVICE_REVENUE,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_RETURNS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_DISCOUNT,
                com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_SURPLUS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_COGS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY_ADJUSTMENTS,
                "5201", "5202", "5203", "5204", "5205", "5206"
            };
            for (String code : groupCodes) {
                Account parent = accDao.getAccountByCodeSync(code);
                if (parent == null) continue;
                if (parent.isLeaf) {
                    if (accDao.countJournalLinesForAccountSync(parent.id) > 0) {
                        throw new IllegalStateException("P1-1: account " + code + " has historical journal lines; no local reassignment is allowed.");
                    }
                    parent.isLeaf = false;
                    parent.updatedAt = System.currentTimeMillis();
                    parent.isSynced = false;
                    accDao.update(parent);
                }

                String rank4Code = code + "01";
                Account existingChild = accDao.getAccountByCodeSync(rank4Code);
                if (existingChild == null) {
                    if (com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS.equals(code)
                            && accDao.countJournalLinesForAccountSync(parent.id) == 0
                            && accDao.countBoxesForAccountSync(parent.id) == 0) {
                        continue;
                    }
                    Account child = new Account();
                    child.code = rank4Code;
                    if (com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES.equals(code)) {
                        child.name = "الصندوق الرئيسي";
                    } else if (com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY.equals(code)) {
                        child.name = "المخزن الرئيسي";
                    } else {
                        child.name = parent.name;
                    }
                    child.type = parent.type;
                    child.nature = parent.nature;
                    child.parentId = parent.id;
                    child.level = Math.max(4, parent.level + 1);
                    child.isLeaf = true;
                    child.isActive = true;
                    child.isSystem = parent.isSystem;
                    accDao.insert(child);
                    existingChild = child;
                }
                if (existingChild != null && !parent.id.equals(existingChild.id)) {
                    // Keep historical journal_entry_lines.account_id immutable.
                    if (com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES.equals(code)
                            || com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS.equals(code)) {
                        java.util.List<Box> allBoxes = db.boxDao().getAllBoxesSync();
                        if (allBoxes != null) {
                            long nowTs = System.currentTimeMillis();
                            for (Box b : allBoxes) {
                                if (b != null && parent.id.equals(b.accountId)) {
                                    b.accountId = existingChild.id;
                                    b.updatedAt = nowTs;
                                    b.isSynced = false;
                                    db.boxDao().update(b);
                                }
                            }
                        }
                    }
                }
            }
        });
    }

    public static String nextRank4Code(AccountDao accDao, String parentCode, String fallbackPrefix) {
        String base = (parentCode != null && !parentCode.trim().isEmpty()) ? parentCode.trim() : fallbackPrefix;
        int seq = 1;
        while (seq < 999) {
            String candidate = base + String.format(java.util.Locale.US, "%02d", seq);
            if (accDao.getAccountByCodeSync(candidate) == null) {
                return candidate;
            }
            seq++;
        }
        return base + System.currentTimeMillis();
    }

    private static void ensureSystemAccountsAndBoxLink(Context appContext) {
        if (INSTANCE == null) return;
        AccountDao accountDao = INSTANCE.accountDao();
        if (accountDao.getCount() == 0) return;

        boolean insertedMissing = false;
        Account currentLiab = accountDao.getAccountByCodeSync("21");
        if (currentLiab != null) {
            if (accountDao.getAccountByCodeSync(AccountConstants.CODE_VAT_OUTPUT) == null) {
                accountDao.insert(new Account(appContext.getString(R.string.seed_acc_vat_output), AccountConstants.CODE_VAT_OUTPUT, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, true, currentLiab.id));
                insertedMissing = true;
            }
            if (accountDao.getAccountByCodeSync(AccountConstants.CODE_EMPLOYEES) == null) {
                accountDao.insert(new Account(appContext.getString(R.string.seed_acc_employees), AccountConstants.CODE_EMPLOYEES, AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, false, currentLiab.id));
                insertedMissing = true;
            }
        }

        Account revenue = accountDao.getAccountByCodeSync(AccountConstants.CODE_REVENUE);
        if (revenue != null) {
            if (accountDao.getAccountByCodeSync(AccountConstants.CODE_SALES_RETURNS) == null) {
                accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_returns), AccountConstants.CODE_SALES_RETURNS, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));
                insertedMissing = true;
            }
            if (accountDao.getAccountByCodeSync(AccountConstants.CODE_SALES_DISCOUNT) == null) {
                accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_discount), AccountConstants.CODE_SALES_DISCOUNT, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));
                insertedMissing = true;
            }
        }

        Account expenses = accountDao.getAccountByCodeSync(AccountConstants.CODE_EXPENSES);
        if (expenses != null && accountDao.getAccountByCodeSync(AccountConstants.CODE_INVENTORY_ADJUSTMENTS) == null) {
            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_inventory_adjustments), AccountConstants.CODE_INVENTORY_ADJUSTMENTS, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, expenses.id));
            insertedMissing = true;
        }

        // تأكيد حماية كل الحسابات الأساسية المزروعة مع النظام
        if (accountDao.getAccountByCodeSync(AccountConstants.CODE_CASH_IN_TRANSIT) == null) {
            Account cashBoxesGroup = accountDao.getAccountByCodeSync(AccountConstants.CODE_CASH_BOXES);
            String parentId = cashBoxesGroup != null ? cashBoxesGroup.id : null;
            int level = cashBoxesGroup != null ? Math.max(4, cashBoxesGroup.level + 1) : 4;
            if (cashBoxesGroup != null && cashBoxesGroup.isLeaf) {
                cashBoxesGroup.isLeaf = false;
                cashBoxesGroup.updatedAt = System.currentTimeMillis();
                cashBoxesGroup.isSynced = false;
                accountDao.update(cashBoxesGroup);
            }
            Account transitAcc = new Account(
                    "نقدية تحت التسليم (حساب وسيط)",
                    AccountConstants.CODE_CASH_IN_TRANSIT,
                    AccountType.ASSET.name(),
                    AccountNature.DEBIT.name(),
                    level,
                    true,
                    parentId
            );
            transitAcc.isSystem = true;
            transitAcc.isActive = true;
            transitAcc.isSynced = false;
            accountDao.insert(transitAcc);
            insertedMissing = true;
        }

        accountDao.markSystemAccountsByCodesSync(AccountConstants.getSystemAccountCodes());
        if (insertedMissing) {
            ensureRank4HierarchyAndReconcile(INSTANCE);
        }

        // ترحيل رمز الريال القديم (ر.ي) إلى الرمز البرمجي ﷼ وتعبئة الفكة التلقائية للعملات القائمة
        try {
            CurrencyDao curDao = INSTANCE.currencyDao();
            java.util.List<Currency> allCurs = curDao.getAllCurrenciesSync();
            boolean isAr = "ar".equalsIgnoreCase(com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(appContext));
            if (allCurs != null) {
                for (Currency c : allCurs) {
                    boolean changed = false;
                    String normSym = com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(c.code, c.symbol);
                    if (normSym != null && !normSym.equals(c.symbol)) {
                        c.symbol = normSym;
                        changed = true;
                    }
                    if (c.subunitName == null || c.subunitName.trim().isEmpty()) {
                        c.subunitName = com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit(c.code, isAr);
                        changed = true;
                    }
                    if (changed) {
                        c.updatedAt = System.currentTimeMillis();
                        curDao.update(c);
                    }
                }
            }
            com.hpp.accountantpro.utils.PrefsManager pm = com.hpp.accountantpro.utils.PrefsManager.getInstance(appContext);
            String savedSym = pm.getString(com.hpp.accountantpro.utils.PrefsManager.KEY_CURRENCY_SYMBOL, "");
            String normPrefSym = com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(
                    pm.getString(com.hpp.accountantpro.utils.PrefsManager.KEY_CURRENCY_CODE, ""), savedSym);
            if (!savedSym.isEmpty() && !savedSym.equals(normPrefSym)) {
                pm.saveString(com.hpp.accountantpro.utils.PrefsManager.KEY_CURRENCY_SYMBOL, normPrefSym);
            }
        } catch (Exception e) {
            android.util.Log.e("AppDatabase", "Database maintenance failed", e);
        }
    }



    public static final androidx.room.migration.Migration MIGRATION_18_19 = new androidx.room.migration.Migration(18,19){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            db.execSQL("CREATE TABLE IF NOT EXISTS `fixed_asset_categories` (`id` TEXT NOT NULL, `name_ar` TEXT, `name_en` TEXT, `asset_code` TEXT, `contra_code` TEXT, `expense_code` TEXT, `sort_order` INTEGER NOT NULL, `is_system` INTEGER NOT NULL, PRIMARY KEY(`id`))");
            db.execSQL("INSERT OR IGNORE INTO fixed_asset_categories (id,name_ar,name_en,asset_code,contra_code,expense_code,sort_order,is_system) VALUES ('EQUIPMENT','أجهزة ومعدات','Equipment','120101','120102','520701',1,1)");
            db.execSQL("INSERT OR IGNORE INTO fixed_asset_categories (id,name_ar,name_en,asset_code,contra_code,expense_code,sort_order,is_system) VALUES ('FURNITURE','أثاث ومفروشات','Furniture & fixtures','120201','120202','520702',2,1)");
            db.execSQL("INSERT OR IGNORE INTO fixed_asset_categories (id,name_ar,name_en,asset_code,contra_code,expense_code,sort_order,is_system) VALUES ('VEHICLES','سيارات ووسائل نقل','Vehicles','120301','120302','520703',3,1)");
            db.execSQL("INSERT OR IGNORE INTO fixed_asset_categories (id,name_ar,name_en,asset_code,contra_code,expense_code,sort_order,is_system) VALUES ('BUILDINGS','مباني وإنشاءات','Buildings','120401','120402','520704',4,1)");
        }
    };
    public abstract com.hpp.accountantpro.data.dao.FixedAssetCategoryDao fixedAssetCategoryDao();

    public static final androidx.room.migration.Migration MIGRATION_19_20 =
            new androidx.room.migration.Migration(19,20){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            db.execSQL("ALTER TABLE `stock_movements` ADD COLUMN `lot_code` TEXT");
            db.execSQL("ALTER TABLE `stock_movements` ADD COLUMN `lot_expiry` TEXT");
        }
    };

    public static final androidx.room.migration.Migration MIGRATION_20_21 = new androidx.room.migration.Migration(20,21){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            db.execSQL("ALTER TABLE stores ADD COLUMN keeper TEXT");
            db.execSQL("ALTER TABLE stores ADD COLUMN contact_phone TEXT");
            db.execSQL("ALTER TABLE stores ADD COLUMN notes TEXT");
        }
    };
    public static final androidx.room.migration.Migration MIGRATION_21_22 = new androidx.room.migration.Migration(21,22){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            db.execSQL("ALTER TABLE vouchers ADD COLUMN debt_split TEXT");
        }
    };
    public static final androidx.room.migration.Migration MIGRATION_23_24 = new androidx.room.migration.Migration(23,24){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            for(String table:new String[]{"invoice_headers","vouchers"}){
                db.execSQL("ALTER TABLE "+table+" ADD COLUMN cloud_revision TEXT");
                db.execSQL("ALTER TABLE "+table+" ADD COLUMN cloud_conflict INTEGER NOT NULL DEFAULT 0");
            }
        }
    };
    public static final androidx.room.migration.Migration MIGRATION_22_23 = new androidx.room.migration.Migration(22,23){
        @Override public void migrate(@NonNull androidx.sqlite.db.SupportSQLiteDatabase db){
            db.execSQL("ALTER TABLE products ADD COLUMN expiry_warning_days INTEGER");
        }
    };
}
