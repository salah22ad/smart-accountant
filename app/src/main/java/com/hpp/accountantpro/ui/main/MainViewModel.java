package com.hpp.accountantpro.ui.main;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.DashboardDao;
import com.hpp.accountantpro.data.dao.DashboardDao.ProfitLossData;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class MainViewModel extends AndroidViewModel {

    private final DashboardDao dashboardDao;
    private final SessionManager sessionManager;
    private final PrefsManager prefsManager;

    // الفلتر الزمني (بداية ونهاية الفترة)
    private final MutableLiveData<Long[]> dateRange = new MutableLiveData<>();

    // البيانات الأصلية من قاعدة البيانات
    private final LiveData<Double> totalSales;
    private final LiveData<Double> totalCashIn;
    private final LiveData<Double> currentCashBalance;
    private final LiveData<Integer> lowStockCount;
    private final LiveData<ProfitLossData> profitLossData;
    private final LiveData<Integer> invoiceCount;

    // بيانات البطاقات الإحصائية
    private final MutableLiveData<List<StatsCardAdapter.StatsCardData>> statsCardsData = new MutableLiveData<>();

    // بيانات النشاطات الأخيرة
    private final MutableLiveData<List<ActivityItem>> recentActivities = new MutableLiveData<>();

    // بيانات الرسم البياني للمبيعات
    private final MutableLiveData<List<ChartDataPoint>> salesChartData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChartDataPoint>> profitChartData = new MutableLiveData<>(new ArrayList<>());

    // الفترات الزمنية للرسم البياني
    public static final int CHART_PERIOD_DAILY = 0;
    public static final int CHART_PERIOD_WEEKLY = 1;
    public static final int CHART_PERIOD_MONTHLY = 2;
    private final MutableLiveData<Integer> chartPeriod = new MutableLiveData<>(CHART_PERIOD_DAILY);

    // معلومات المستخدم
    public final User currentUser;

    public MainViewModel(@NonNull Application application) {
        super(application);
        dashboardDao = AppDatabase.getDatabase(application).dashboardDao();
        sessionManager = SessionManager.getInstance(application);
        prefsManager = new PrefsManager(application);
        currentUser = sessionManager.getCurrentUser();

        // افتراضياً: بيانات اليوم
        setFilterToday();

        // ربط البيانات بالفلتر
        totalSales = Transformations.switchMap(dateRange, range ->
                dashboardDao.getSalesTotal(range[0], range[1]));

        totalCashIn = Transformations.switchMap(dateRange, range ->
                dashboardDao.getCashInTotal(range[0], range[1]));

        profitLossData = Transformations.switchMap(dateRange, range ->
                dashboardDao.getProfitLoss(range[0], range[1]));

        invoiceCount = Transformations.switchMap(dateRange, range ->
                dashboardDao.getInvoiceCount(range[0], range[1]));

        currentCashBalance = dashboardDao.getCurrentCashBalance();
        lowStockCount = dashboardDao.getLowStockCount();

        // تحميل بيانات البطاقات
        loadStatsCardsData();

        // تحميل النشاطات الأخيرة
        loadRecentActivities();

        // تحميل بيانات الرسم البياني
        loadChartData();
    }

    /**
     * تحميل بيانات البطاقات الإحصائية
     */
    private void loadStatsCardsData() {
        List<StatsCardAdapter.StatsCardData> cards = new ArrayList<>();

        // الحصول على السياق
        Application app = getApplication();

        // بطاقة المبيعات
        cards.add(new StatsCardAdapter.StatsCardData(
                "sales",
                app.getString(R.string.total_sales),
                0,
                R.drawable.ic_trending_up,
                12.5,
                true,
                StatsCardAdapter.CardType.CURRENCY
        ));

        // بطاقة الأرباح
        cards.add(new StatsCardAdapter.StatsCardData(
                "profit",
                app.getString(R.string.total_profit),
                0,
                R.drawable.ic_monetization_on,
                8.3,
                true,
                StatsCardAdapter.CardType.CURRENCY
        ));

        // بطاقة المخزون المنخفض
        cards.add(new StatsCardAdapter.StatsCardData(
                "inventory",
                app.getString(R.string.low_stock_count),
                0,
                R.drawable.ic_inventory,
                5.0,
                false,
                StatsCardAdapter.CardType.COUNT
        ));

        // بطاقة الطلبات
        cards.add(new StatsCardAdapter.StatsCardData(
                "orders",
                app.getString(R.string.today_orders),
                0,
                R.drawable.ic_receipt,
                15.0,
                true,
                StatsCardAdapter.CardType.COUNT
        ));

        // بطاقة الرصيد النقدي
        cards.add(new StatsCardAdapter.StatsCardData(
                "cash",
                app.getString(R.string.cash_balance),
                0,
                R.drawable.ic_wallet,
                0.0,
                true,
                StatsCardAdapter.CardType.CURRENCY
        ));

        statsCardsData.setValue(cards);
    }

    /**
     * تحديث بيانات البطاقات بالقيم الفعلية
     */
    public void updateStatsCardsValues(Double sales, Double profit, Integer lowStock, Integer orders, Double cashBalance) {
        List<StatsCardAdapter.StatsCardData> current = statsCardsData.getValue();
        if (current == null) return;

        if (current.size() > 0) current.get(0).value = sales != null ? sales : 0.0;
        if (current.size() > 1) current.get(1).value = profit != null ? profit : 0.0;
        if (current.size() > 2) current.get(2).value = lowStock != null ? lowStock : 0;
        if (current.size() > 3) current.get(3).value = orders != null ? orders : 0;
        if (current.size() > 4) current.get(4).value = cashBalance != null ? cashBalance : 0;

        statsCardsData.setValue(current);
    }

    /**
     * تنسيق قيمة البطاقة الإحصائية
     */
    public String formatStatsCardValue(StatsCardAdapter.StatsCardData card) {
        if (card.cardType == StatsCardAdapter.CardType.CURRENCY) {
            return UIHelper.formatCurrency(card.value, prefsManager);
        } else {
            return String.valueOf((int) card.value);
        }
    }

    /**
     * تحميل بيانات الرسم البياني
     */
    private void loadChartData() {
        Long[] range = dateRange.getValue();
        if (range == null) return;

        List<ChartDataPoint> salesPoints = new ArrayList<>();
        List<ChartDataPoint> profitPoints = new ArrayList<>();

        // بيانات تجريبية للرسم البياني
        // في التطبيق الفعلي، يجب استبدال هذا بالبيانات من قاعدة البيانات
        int period = chartPeriod.getValue() != null ? chartPeriod.getValue() : CHART_PERIOD_DAILY;

        if (period == CHART_PERIOD_DAILY) {
            // بيانات كل ساعة
            for (int i = 8; i <= 20; i++) {
                salesPoints.add(new ChartDataPoint(i + ":00", Math.random() * 5000 + 1000));
                profitPoints.add(new ChartDataPoint(i + ":00", Math.random() * 2000 + 500));
            }
        } else if (period == CHART_PERIOD_WEEKLY) {
            // بيانات كل يوم
            Application app = getApplication();
            String[] days = {app.getString(R.string.day_sat), app.getString(R.string.day_sun), app.getString(R.string.day_mon), app.getString(R.string.day_tue), app.getString(R.string.day_wed), app.getString(R.string.day_thu), app.getString(R.string.day_fri)};
            for (int i = 0; i < 7; i++) {
                salesPoints.add(new ChartDataPoint(days[i], Math.random() * 10000 + 3000));
                profitPoints.add(new ChartDataPoint(days[i], Math.random() * 4000 + 1000));
            }
        } else {
            // بيانات شهرية
            for (int i = 1; i <= 30; i++) {
                salesPoints.add(new ChartDataPoint(i + "", Math.random() * 8000 + 2000));
                profitPoints.add(new ChartDataPoint(i + "", Math.random() * 3000 + 800));
            }
        }

        salesChartData.setValue(salesPoints);
        profitChartData.setValue(profitPoints);
    }

    /**
     * تغيير الفترة الزمنية للرسم البياني
     */
    public void setChartPeriod(int period) {
        chartPeriod.setValue(period);
        loadChartData();
    }

    /**
     * تحميل النشاطات الأخيرة
     */
    private void loadRecentActivities() {
        List<ActivityItem> activities = new ArrayList<>();

        // بيانات تجريبية - يجب استبدالها بالبيانات الفعلية من قاعدة البيانات
        activities.add(new ActivityItem(
                "1",
                ActivityItem.TYPE_INVOICE,
                getApplication().getString(R.string.sample_sales_invoice),
                getApplication().getString(R.string.sample_customer),
                System.currentTimeMillis() - 300000,
                1250.00,
                ActivityItem.STATUS_COMPLETED
        ));

        activities.add(new ActivityItem(
                "2",
                ActivityItem.TYPE_PAYMENT,
                getApplication().getString(R.string.sample_receipt_voucher),
                getApplication().getString(R.string.sample_from_company_1),
                System.currentTimeMillis() - 900000,
                3500.00,
                ActivityItem.STATUS_COMPLETED
        ));

        activities.add(new ActivityItem(
                "3",
                ActivityItem.TYPE_INVOICE,
                getApplication().getString(R.string.sample_sales_invoice_2),
                getApplication().getString(R.string.sample_customer_2),
                System.currentTimeMillis() - 3600000,
                780.50,
                ActivityItem.STATUS_COMPLETED
        ));

        activities.add(new ActivityItem(
                "4",
                ActivityItem.TYPE_PURCHASE,
                getApplication().getString(R.string.sample_purchase_invoice),
                getApplication().getString(R.string.sample_from_supplier_1),
                System.currentTimeMillis() - 7200000,
                -2100.00,
                ActivityItem.STATUS_COMPLETED
        ));

        activities.add(new ActivityItem(
                "5",
                ActivityItem.TYPE_INVOICE,
                getApplication().getString(R.string.sample_sales_invoice_3),
                getApplication().getString(R.string.sample_customer_3),
                System.currentTimeMillis() - 86400000,
                560.00,
                ActivityItem.STATUS_COMPLETED
        ));

        recentActivities.setValue(activities);
    }

    // --- Public Getters ---
    public LiveData<Double> getTotalSales() { return totalSales; }
    public LiveData<Double> getTotalCashIn() { return totalCashIn; }
    public LiveData<ProfitLossData> getProfitLossData() { return profitLossData; }
    public LiveData<Double> getCurrentCashBalance() { return currentCashBalance; }
    public LiveData<Integer> getLowStockCount() { return lowStockCount; }
    public LiveData<Integer> getInvoiceCount() { return invoiceCount; }

    // getters جديدة
    public LiveData<List<StatsCardAdapter.StatsCardData>> getStatsCardsData() { return statsCardsData; }
    public LiveData<List<ActivityItem>> getRecentActivities() { return recentActivities; }
    public LiveData<List<ChartDataPoint>> getSalesChartData() { return salesChartData; }
    public LiveData<List<ChartDataPoint>> getProfitChartData() { return profitChartData; }
    public LiveData<Integer> getChartPeriod() { return chartPeriod; }

    // --- Filters ---
    public void setFilterToday() {
        dateRange.setValue(getStartEndTimes(0));
        loadRecentActivities();
        loadChartData();
    }
    public void setFilterWeek() {
        dateRange.setValue(getStartEndTimes(1));
        loadRecentActivities();
        loadChartData();
    }
    public void setFilterMonth() {
        dateRange.setValue(getStartEndTimes(2));
        loadRecentActivities();
        loadChartData();
    }

    private Long[] getStartEndTimes(int type) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        long start = cal.getTimeInMillis();
        long end = System.currentTimeMillis();

        if (type == 1) { // Week
            cal.set(Calendar.DAY_OF_WEEK, cal.getFirstDayOfWeek());
            start = cal.getTimeInMillis();
        } else if (type == 2) { // Month
            cal.set(Calendar.DAY_OF_MONTH, 1);
            start = cal.getTimeInMillis();
        }
        return new Long[]{start, end};
    }

    /**
     * فئة بيانات النشاط
     */
    public static class ActivityItem {
        public static final int TYPE_INVOICE = 1;
        public static final int TYPE_PAYMENT = 2;
        public static final int TYPE_PURCHASE = 3;
        public static final int TYPE_RECEIPT = 4;

        public static final int STATUS_COMPLETED = 1;
        public static final int STATUS_PENDING = 2;
        public static final int STATUS_CANCELLED = 3;

        public String id;
        public int type;
        public String title;
        public String description;
        public long timestamp;
        public double amount;
        public int status;

        public ActivityItem(String id, int type, String title, String description, long timestamp, double amount) {
            this(id, type, title, description, timestamp, amount, STATUS_COMPLETED);
        }

        public ActivityItem(String id, int type, String title, String description, long timestamp, double amount, int status) {
            this.id = id;
            this.type = type;
            this.title = title;
            this.description = description;
            this.timestamp = timestamp;
            this.amount = amount;
            this.status = status;
        }

        public int getIconResource() {
            switch (type) {
                case TYPE_INVOICE:
                    return R.drawable.ic_receipt;
                case TYPE_PURCHASE:
                    return R.drawable.ic_shopping_cart;
                case TYPE_PAYMENT:
                case TYPE_RECEIPT:
                    return R.drawable.ic_money;
                default:
                    return R.drawable.ic_receipt;
            }
        }

        public int getStatusColor() {
            switch (status) {
                case STATUS_PENDING:
                    return R.color.warning_color;
                case STATUS_CANCELLED:
                    return R.color.error_color;
                default:
                    return amount >= 0 ? R.color.colorPositive : R.color.colorNegative;
            }
        }

        public int getTypeIconColor() {
            switch (type) {
                case TYPE_INVOICE:
                    return R.color.colorPrimary;
                case TYPE_PURCHASE:
                    return R.color.colorSecondary;
                case TYPE_PAYMENT:
                case TYPE_RECEIPT:
                    return R.color.colorSuccess;
                default:
                    return R.color.primary_text_color;
            }
        }
    }

    /**
     * فئة بيانات نقطة الرسم البياني
     */
    public static class ChartDataPoint {
        public String label;
        public double value;

        public ChartDataPoint(String label, double value) {
            this.label = label;
            this.value = value;
        }

        public ChartDataPoint(String label, float value) {
            this.label = label;
            this.value = value;
        }
    }
}
