package com.hpp.accountantpro.data;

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
        Currency.class
}, version = 1, exportSchema = false)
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
    private static volatile AppDatabase INSTANCE;
    private static final int NUMBER_OF_THREADS = 4;
    public static final ExecutorService databaseWriteExecutor = Executors.newFixedThreadPool(NUMBER_OF_THREADS);

    public static AppDatabase getDatabase(final Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                                    AppDatabase.class, "accountant_pro_db")
                            .addCallback(sRoomDatabaseCallback) // تفعيل الزرع الأولي للبيانات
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
    private static final RoomDatabase.Callback sRoomDatabaseCallback = new RoomDatabase.Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            super.onCreate(db);
            databaseWriteExecutor.execute(() -> {

                // 1. إضافة المستخدم المدير (Admin)
                UserDao userDao = INSTANCE.userDao();
                if (userDao.getCount() == 0) {
                    User admin = new User();
                    admin.fullName = "المدير العام";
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
                currency.name = "ريال يمني";
                currency.code = "YER";
                currency.symbol = "ر.ي";
                currency.exchangeRate = 1.0;
                currency.isBaseCurrency = true;
                currencyDao.insert(currency); // سيتم توليد ID تلقائي

                // 3. المخزن الافتراضي (هام لحل مشكلة إضافة الصنف)
                StoreDao storeDao = INSTANCE.storeDao();
                Store mainStore = new Store();
                mainStore.name = "المخزن الرئيسي";
                mainStore.location = "المقر الرئيسي";
                storeDao.insert(mainStore);

                // 4. الصندوق الرئيسي (هام لحل مشكلة الفاتورة النقدية)
                BoxDao boxDao = INSTANCE.boxDao();
                Box mainBox = new Box();
                mainBox.name = "الصندوق الرئيسي";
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
                    Account assets = new Account("الأصول", "1", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 1, false, null);
                    accountDao.insert(assets);

                    // 1.1 الأصول المتداولة
                    Account currentAssets = new Account("الأصول المتداولة", "11", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
                    accountDao.insert(currentAssets);

                    // 1.1.1 النقدية
                    accountDao.insert(new Account("النقدية بالصناديق", "1101", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id)); // IsLeaf = true لأننا يمكن أن نربط الصناديق بها أو نجعلها أب لصناديق فرعية
                    accountDao.insert(new Account("البنوك", "1102", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id));

                    // 1.1.3 العملاء (حساب رئيسي يندرج تحته العملاء)
                    accountDao.insert(new Account("العملاء", "1103", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, false, currentAssets.id));

                    // 1.1.4 المخزون
                    accountDao.insert(new Account("مخزون البضاعة", "1104", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, currentAssets.id));

                    // 1.2 الأصول الثابتة
                    Account fixedAssets = new Account("الأصول الثابتة", "12", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 2, false, assets.id);
                    accountDao.insert(fixedAssets);
                    accountDao.insert(new Account("أجهزة ومعدات", "1201", AccountType.ASSET.name(), AccountNature.DEBIT.name(), 3, true, fixedAssets.id));

                    // -----------------------------------------------------------
                    // 2. الخصوم (Liabilities) - المستوى الأول
                    // -----------------------------------------------------------
                    Account liabilities = new Account("الخصوم", "2", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(liabilities);

                    // 2.1 الخصوم المتداولة
                    Account currentLiab = new Account("الخصوم المتداولة", "21", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 2, false, liabilities.id);
                    accountDao.insert(currentLiab);

                    // 2.1.1 الموردين (حساب رئيسي)
                    accountDao.insert(new Account("الموردين", "2101", AccountType.LIABILITY.name(), AccountNature.CREDIT.name(), 3, false, currentLiab.id));

                    // -----------------------------------------------------------
                    // 3. حقوق الملكية (Equity)
                    // -----------------------------------------------------------
                    Account equity = new Account("حقوق الملكية", "3", AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(equity);
                    accountDao.insert(new Account("رأس المال", "3101", AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));

                    // -----------------------------------------------------------
                    // 4. الإيرادات (Revenues)
                    // -----------------------------------------------------------
                    Account revenue = new Account("الإيرادات", "4", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 1, false, null);
                    accountDao.insert(revenue);
                    accountDao.insert(new Account("إيرادات المبيعات", "4101", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));
                    accountDao.insert(new Account("إيرادات خدمات", "4102", AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));

                    // -----------------------------------------------------------
                    // 5. المصروفات (Expenses)
                    // -----------------------------------------------------------
                    Account expenses = new Account("المصروفات", "5", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 1, false, null);
                    accountDao.insert(expenses);

                    // 5.1 تكلفة المبيعات
                    accountDao.insert(new Account("تكلفة البضاعة المباعة", "5101", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, expenses.id));

                    // 5.2 المصروفات الإدارية والعمومية
                    Account adminExp = new Account("مصروفات إدارية", "52", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 2, false, expenses.id);
                    accountDao.insert(adminExp);
                    accountDao.insert(new Account("الرواتب والأجور", "5201", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                    accountDao.insert(new Account("إيجارات", "5202", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                    accountDao.insert(new Account("كهرباء ومياه", "5203", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));
                }
            });
        }
    };
}