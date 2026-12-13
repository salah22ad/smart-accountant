package com.hpp.accountantpro.data;

import com.hpp.accountantpro.R;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.hpp.accountantpro.data.dao.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(entities = {
        User.class,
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
        AuditLog.class
}, version = 1, exportSchema = true)
public abstract class AppDatabase extends RoomDatabase {

    // --- تعريف DAOs ---
    public abstract UserDao userDao();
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
    private static volatile AppDatabase INSTANCE;
    private static final int NUMBER_OF_THREADS = 4;
    public static final ExecutorService databaseWriteExecutor = Executors.newFixedThreadPool(NUMBER_OF_THREADS);

    public static AppDatabase getDatabase(final Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                                    AppDatabase.class, "accountant_pro_db")
                            .addCallback(createCallback(context.getApplicationContext())) // تفعيل الزرع الأولي للبيانات
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    /**
     * هذا الكود يعمل مرة واحدة فقط عند إنشاء قاعدة البيانات لأول مرة
     * لزرع (Seed) البيانات الافتراضية: المستخدم المدير + شجرة الحسابات
     */
    private static RoomDatabase.Callback createCallback(final Context appContext) {
        return new RoomDatabase.Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            super.onCreate(db);
            databaseWriteExecutor.execute(() -> {

                // 1. إضافة المستخدم المدير (Admin)
                UserDao userDao = INSTANCE.userDao();
                if (userDao.getCount() == 0) {
                    User admin = new User();
                    admin.fullName = appContext.getString(R.string.seed_admin_full_name);
                    admin.username = "admin";
                    // تشفير كلمة المرور 123456
                    admin.passwordHash = SecurityHelper.hashPassword("123456");
                    admin.isSuperAdmin = true;
                    admin.roleTitle = "System Admin";

                    // منح كافة الصلاحيات
                    admin.canAccessSettings = true;
                    admin.canManageUsers = true;
                    admin.canOpenPOS = true;
                    admin.canViewCapital = true;
                    admin.canAccessInventory = true;
                    admin.canAccessPurchases = true;
                    admin.canChangePrice = true;
                    admin.canApplyDiscount = true;
                    admin.canDeleteItem = true;
                    admin.canDoReturn = true;
                    admin.canViewMySales = true;
                    admin.canViewCostPrice = true;
                    admin.canEditStock = true;
                    admin.canAddExpense = true;


                    userDao.insert(admin);
                }

                CurrencyDao currencyDao = INSTANCE.currencyDao();
                Currency currency = new Currency();
                currency.name = appContext.getString(R.string.seed_currency_name);
                currency.code = "YER";
                currency.symbol = appContext.getString(R.string.default_currency_symbol);
                currency.exchangeRate = 1.0;
                currency.isBaseCurrency = true;
                currencyDao.insert(currency); // سيتم توليد ID تلقائي

                // 3. المخزن الافتراضي (هام لحل مشكلة إضافة الصنف)
                StoreDao storeDao = INSTANCE.storeDao();
                Store mainStore = new Store();
                mainStore.name = appContext.getString(R.string.seed_main_store_name);
                mainStore.location = appContext.getString(R.string.seed_main_store_location);
                storeDao.insert(mainStore);

                // 4. الصندوق الرئيسي (هام لحل مشكلة الفاتورة النقدية)
                BoxDao boxDao = INSTANCE.boxDao();
                Box mainBox = new Box();
                mainBox.name = appContext.getString(R.string.seed_main_box_name);
                mainBox.currencyId = currency.id; // ربط بالعملة التي أنشأناها
                mainBox.balance = 0.0;
                boxDao.insert(mainBox);

                // 3. بناء شجرة الحسابات القياسية
                AccountDao accountDao = INSTANCE.accountDao();

                // لكي لا نكرر البيانات
                if (accountDao.getAllAccountsSync().isEmpty()) { // تأكد من وجود دالة getAllAccountsSync أو استخدم getCount

                    // -----------------------------------------------------------
                    // 1. الأصول (Assets) - المستوى الأول
                    // -----------------------------------------------------------
                    Account assets = new Account(appContext.getString(R.string.seed_acc_assets), "1", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 1, false, null);
                    accountDao.insert(assets);

                    // 1.1 الأصول المتداولة
                    Account currentAssets = new Account(appContext.getString(R.string.seed_acc_current_assets), "11", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
                    accountDao.insert(currentAssets);

                    // 1.1.1 النقدية
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cash_boxes), "1101", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id)); // IsLeaf = true لأننا يمكن أن نربط الصناديق بها أو نجعلها أب لصناديق فرعية
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_banks), "1102", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id));

                    // 1.1.3 العملاء (حساب رئيسي يندرج تحته العملاء)
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_customers), "1103", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id));

                    // 1.1.4 المخزون
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_inventory), "1104", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id));

                    // 1.2 الأصول الثابتة
                    Account fixedAssets = new Account(appContext.getString(R.string.seed_acc_fixed_assets), "12", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
                    accountDao.insert(fixedAssets);
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_equipment), "1201", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, fixedAssets.id));

                    // -----------------------------------------------------------
                    // 2. الخصوم (Liabilities) - المستوى الأول
                    // -----------------------------------------------------------
                    Account liabilities = new Account(appContext.getString(R.string.seed_acc_liabilities), "2", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(liabilities);

                    // 2.1 الخصوم المتداولة
                    Account currentLiab = new Account(appContext.getString(R.string.seed_acc_current_liabilities), "21", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 2, false, liabilities.id);
                    accountDao.insert(currentLiab);

                    // 2.1.1 الموردين (حساب رئيسي)
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_suppliers), "2101", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, false, currentLiab.id));

                    // -----------------------------------------------------------
                    // 3. حقوق الملكية (Equity)
                    // -----------------------------------------------------------
                    Account equity = new Account(appContext.getString(R.string.seed_acc_equity), "3", AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(equity);
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_capital), "3101", AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));

                    // -----------------------------------------------------------
                    // 4. الإيرادات (Revenues)
                    // -----------------------------------------------------------
                    Account revenue = new Account(appContext.getString(R.string.seed_acc_revenue), "4", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(revenue);
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_revenue), "4101", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_service_revenue), "4102", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));

                    // -----------------------------------------------------------
                    // 5. المصروفات (Expenses)
                    // -----------------------------------------------------------
                    Account expenses = new Account(appContext.getString(R.string.seed_acc_expenses), "5", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 1, false, null);
                    accountDao.insert(expenses);

                    // 5.1 تكلفة المبيعات
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cogs), "5101", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, expenses.id));

                    // 5.2 المصروفات الإدارية والعمومية
                    Account adminExp = new Account(appContext.getString(R.string.seed_acc_admin_expenses), "52", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 2, false, expenses.id);
                    accountDao.insert(adminExp);
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_salaries), "5201", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_rent), "5202", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                    accountDao.insert(new Account(appContext.getString(R.string.seed_acc_utilities), "5203", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                }
            });
        }
            };
    }
}