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
import com.hpp.accountantpro.data.dao.DashboardDao.InvoiceChartRow;
import com.hpp.accountantpro.data.dao.DashboardDao.ProfitLossData;
import com.hpp.accountantpro.data.dao.DashboardDao.RecentInvoiceRow;
import com.hpp.accountantpro.data.dao.DashboardDao.RecentVoucherRow;
import com.hpp.accountantpro.data.dao.NotificationDao;
import com.hpp.accountantpro.data.entities.AppNotification;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainViewModel extends AndroidViewModel {

    private final DashboardDao dashboardDao;
    private final NotificationDao notificationDao;
    private final PrefsManager prefsManager;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final MutableLiveData<Long[]> dateRange = new MutableLiveData<>();
    private final LiveData<Double> totalSales;
    private final LiveData<Double> totalCashIn;
    private final LiveData<Double> currentCashBalance;
    private final LiveData<Integer> lowStockCount;
    private final LiveData<Integer> expiringProductsCount;
    private final LiveData<ProfitLossData> profitLossData;
    private final LiveData<Integer> invoiceCount;
    private final LiveData<List<AppNotification>> notifications;

    private final MutableLiveData<List<StatsCardAdapter.StatsCardData>> statsCardsData = new MutableLiveData<>();
    private final MutableLiveData<List<ActivityItem>> recentActivities = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChartDataPoint>> salesChartData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChartDataPoint>> profitChartData = new MutableLiveData<>(new ArrayList<>());

    public static final int CHART_PERIOD_DAILY = 0;
    public static final int CHART_PERIOD_WEEKLY = 1;
    public static final int CHART_PERIOD_MONTHLY = 2;
    private final MutableLiveData<Integer> chartPeriod = new MutableLiveData<>(CHART_PERIOD_DAILY);

    // نسب التغير الحقيقية مقارنة بالفترة السابقة
    private volatile double salesChangePct = 0.0;
    private volatile double profitChangePct = 0.0;
    private volatile double ordersChangePct = 0.0;
    private int activeFilterType = 0; // 0=Today, 1=Week, 2=Month

    public final User currentUser;

    public MainViewModel(@NonNull Application application) {
        super(application);
        AppDatabase db = AppDatabase.getDatabase(application);
        dashboardDao = db.dashboardDao();
        notificationDao = db.notificationDao();
        prefsManager = PrefsManager.getInstance(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();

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
        long expThreshold = com.hpp.accountantpro.utils.StockAuditHelper.expiryThresholdMillis(
                System.currentTimeMillis(), com.hpp.accountantpro.utils.StockAuditHelper.DEFAULT_WARN_DAYS);
        expiringProductsCount = dashboardDao.getExpiringProductsCount(expThreshold);
        notifications = notificationDao.getAllNotifications();

        initStatsCards();
        setFilterToday();
    }

    public LiveData<Integer> getExpiringProductsCount() {
        return expiringProductsCount;
    }

    private void initStatsCards() {
        Application app = getApplication();
        List<StatsCardAdapter.StatsCardData> cards = new ArrayList<>();
        cards.add(new StatsCardAdapter.StatsCardData("sales", app.getString(R.string.total_sales), 0, R.drawable.ic_trending_up, 0, true, StatsCardAdapter.CardType.CURRENCY));
        cards.add(new StatsCardAdapter.StatsCardData("profit", app.getString(R.string.total_profit), 0, R.drawable.ic_monetization_on, 0, true, StatsCardAdapter.CardType.CURRENCY));
        cards.add(new StatsCardAdapter.StatsCardData("inventory", app.getString(R.string.low_stock_count), 0, R.drawable.ic_inventory, 0, false, StatsCardAdapter.CardType.COUNT));
        cards.add(new StatsCardAdapter.StatsCardData("orders", app.getString(R.string.today_orders), 0, R.drawable.ic_receipt, 0, true, StatsCardAdapter.CardType.COUNT));
        cards.add(new StatsCardAdapter.StatsCardData("cash", app.getString(R.string.cash_balance), 0, R.drawable.ic_account_balance_wallet, 0, true, StatsCardAdapter.CardType.CURRENCY));
        statsCardsData.setValue(cards);
    }

    public void updateStatsCardsValues(Double sales, Double profit, Integer lowStock, Integer orders, Double cashBalance) {
        List<StatsCardAdapter.StatsCardData> current = statsCardsData.getValue();
        if (current == null || current.size() < 5) return;

        current.get(0).value = sales != null ? sales : 0.0;
        current.get(0).changePercent = salesChangePct;
        current.get(0).isPositiveChange = salesChangePct >= 0;
        current.get(0).showChange = Math.abs(salesChangePct) >= 0.1;

        current.get(1).value = profit != null ? profit : 0.0;
        current.get(1).changePercent = profitChangePct;
        current.get(1).isPositiveChange = profitChangePct >= 0;
        current.get(1).showChange = Math.abs(profitChangePct) >= 0.1;

        current.get(2).value = lowStock != null ? lowStock : 0;
        current.get(2).showChange = false;

        current.get(3).value = orders != null ? orders : 0;
        current.get(3).changePercent = ordersChangePct;
        current.get(3).isPositiveChange = ordersChangePct >= 0;
        current.get(3).showChange = Math.abs(ordersChangePct) >= 0.1;

        current.get(4).value = cashBalance != null ? cashBalance : 0.0;
        current.get(4).showChange = false;

        statsCardsData.postValue(new ArrayList<>(current));
    }

    public String formatStatsCardValue(StatsCardAdapter.StatsCardData card) {
        if (card.cardType == StatsCardAdapter.CardType.CURRENCY) {
            return UIHelper.formatCurrency(card.value, prefsManager);
        }
        return String.format(Locale.US, "%d", (int) Math.round(card.value));
    }

    public void refreshAllRealData() {
        loadPeriodComparisonMetrics();
        loadRealChartData();
        loadRealRecentActivities();
    }

    private void loadPeriodComparisonMetrics() {
        Long[] range = dateRange.getValue();
        if (range == null) return;
        long start = range[0];
        long end = range[1];
        long duration = Math.max(86400000L, end - start);
        long prevStart = start - duration;
        long prevEnd = start - 1;

        executor.execute(() -> {
            double curSales = dashboardDao.getSalesTotalSync(start, end);
            double prevSales = dashboardDao.getSalesTotalSync(prevStart, prevEnd);
            salesChangePct = calcChangePercent(curSales, prevSales);

            ProfitLossData curPl = dashboardDao.getProfitLossSync(start, end);
            ProfitLossData prevPl = dashboardDao.getProfitLossSync(prevStart, prevEnd);
            double curProfit = curPl != null ? curPl.netProfit() : 0.0;
            double prevProfit = prevPl != null ? prevPl.netProfit() : 0.0;
            profitChangePct = calcChangePercent(curProfit, prevProfit);

            int curOrders = dashboardDao.getInvoiceCountSync(start, end);
            int prevOrders = dashboardDao.getInvoiceCountSync(prevStart, prevEnd);
            ordersChangePct = calcChangePercent(curOrders, prevOrders);

            updateStatsCardsValues(
                    curSales,
                    curProfit,
                    lowStockCount.getValue() != null ? lowStockCount.getValue() : 0,
                    curOrders,
                    currentCashBalance.getValue() != null ? currentCashBalance.getValue() : 0.0
            );
        });
    }

    private double calcChangePercent(double current, double previous) {
        if (Math.abs(previous) < 0.01) {
            return 0.0;
        }
        return ((current - previous) / Math.abs(previous)) * 100.0;
    }

    private void loadRealChartData() {
        int period = chartPeriod.getValue() != null ? chartPeriod.getValue() : CHART_PERIOD_DAILY;
        executor.execute(() -> {
            Application app = getApplication();
            Calendar cal = Calendar.getInstance();
            long end = System.currentTimeMillis();
            long start;

            List<ChartDataPoint> salesPoints = new ArrayList<>();
            List<ChartDataPoint> profitPoints = new ArrayList<>();

            if (period == CHART_PERIOD_DAILY) {
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                start = cal.getTimeInMillis();

                List<InvoiceChartRow> rows = dashboardDao.getChartInvoicesSync(start, end);
                if (rows == null || rows.isEmpty()) {
                    salesChartData.postValue(salesPoints);
                    profitChartData.postValue(profitPoints);
                    return;
                }

                // تجميع في 6 شرائح زمنية على مدار اليوم (كل 4 ساعات) لقراءة واضحة
                double[] revBuckets = new double[6];
                double[] profBuckets = new double[6];
                String[] labels = {"00-04", "04-08", "08-12", "12-16", "16-20", "20-24"};
                Calendar rowCal = Calendar.getInstance();
                for (InvoiceChartRow r : rows) {
                    rowCal.setTimeInMillis(r.date);
                    int idx = Math.min(5, Math.max(0, rowCal.get(Calendar.HOUR_OF_DAY) / 4));
                    revBuckets[idx] += r.revenue;
                    profBuckets[idx] += (r.revenue - r.cost);
                }
                for (int i = 0; i < 6; i++) {
                    salesPoints.add(new ChartDataPoint(labels[i], revBuckets[i]));
                    profitPoints.add(new ChartDataPoint(labels[i], profBuckets[i]));
                }

            } else if (period == CHART_PERIOD_WEEKLY) {
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                cal.add(Calendar.DAY_OF_YEAR, -6);
                start = cal.getTimeInMillis();

                List<InvoiceChartRow> rows = dashboardDao.getChartInvoicesSync(start, end);
                if (rows == null || rows.isEmpty()) {
                    salesChartData.postValue(salesPoints);
                    profitChartData.postValue(profitPoints);
                    return;
                }

                String[] dayNames = {
                        app.getString(R.string.day_sun),
                        app.getString(R.string.day_mon),
                        app.getString(R.string.day_tue),
                        app.getString(R.string.day_wed),
                        app.getString(R.string.day_thu),
                        app.getString(R.string.day_fri),
                        app.getString(R.string.day_sat)
                };
                double[] revBuckets = new double[7];
                double[] profBuckets = new double[7];
                String[] labels = new String[7];

                Calendar labelCal = (Calendar) cal.clone();
                for (int i = 0; i < 7; i++) {
                    labels[i] = dayNames[labelCal.get(Calendar.DAY_OF_WEEK) - 1];
                    labelCal.add(Calendar.DAY_OF_YEAR, 1);
                }

                for (InvoiceChartRow r : rows) {
                    int idx = (int) ((r.date - start) / 86400000L);
                    if (idx >= 0 && idx < 7) {
                        revBuckets[idx] += r.revenue;
                        profBuckets[idx] += (r.revenue - r.cost);
                    }
                }
                for (int i = 0; i < 7; i++) {
                    salesPoints.add(new ChartDataPoint(labels[i], revBuckets[i]));
                    profitPoints.add(new ChartDataPoint(labels[i], profBuckets[i]));
                }

            } else {
                cal.set(Calendar.DAY_OF_MONTH, 1);
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                start = cal.getTimeInMillis();

                List<InvoiceChartRow> rows = dashboardDao.getChartInvoicesSync(start, end);
                if (rows == null || rows.isEmpty()) {
                    salesChartData.postValue(salesPoints);
                    profitChartData.postValue(profitPoints);
                    return;
                }

                // تجميع أسابيع الشهر (W1..W5) لوضوح الرسم البياني على شاشة الهاتف
                double[] revBuckets = new double[5];
                double[] profBuckets = new double[5];
                Calendar rowCal = Calendar.getInstance();
                for (InvoiceChartRow r : rows) {
                    rowCal.setTimeInMillis(r.date);
                    int dayOfMonth = rowCal.get(Calendar.DAY_OF_MONTH);
                    int idx = Math.min(4, Math.max(0, (dayOfMonth - 1) / 7));
                    revBuckets[idx] += r.revenue;
                    profBuckets[idx] += (r.revenue - r.cost);
                }
                for (int i = 0; i < 5; i++) {
                    String label = String.format(Locale.US, "W%d", i + 1);
                    salesPoints.add(new ChartDataPoint(label, revBuckets[i]));
                    profitPoints.add(new ChartDataPoint(label, profBuckets[i]));
                }
            }

            salesChartData.postValue(salesPoints);
            profitChartData.postValue(profitPoints);
        });
    }

    private void loadRealRecentActivities() {
        executor.execute(() -> {
            Application app = getApplication();
            List<ActivityItem> combined = new ArrayList<>();

            List<RecentInvoiceRow> invoices = dashboardDao.getRecentInvoicesSync(10);
            if (invoices != null) {
                for (RecentInvoiceRow inv : invoices) {
                    String num = inv.invoiceNumber != null ? inv.invoiceNumber : "";
                    String title;
                    int type;
                    double signedAmount;

                    if ("PURCHASE".equals(inv.type)) {
                        title = app.getString(R.string.activity_purchase_invoice, num);
                        type = ActivityItem.TYPE_PURCHASE;
                        signedAmount = -Math.abs(inv.netAmount);
                    } else if ("SALES_RETURN".equals(inv.type)) {
                        title = app.getString(R.string.activity_sales_return, num);
                        type = ActivityItem.TYPE_INVOICE;
                        signedAmount = -Math.abs(inv.netAmount);
                    } else if ("PURCHASE_RETURN".equals(inv.type)) {
                        title = app.getString(R.string.activity_purchase_return, num);
                        type = ActivityItem.TYPE_PURCHASE;
                        signedAmount = Math.abs(inv.netAmount);
                    } else {
                        title = app.getString(R.string.activity_sales_invoice, num);
                        type = ActivityItem.TYPE_INVOICE;
                        signedAmount = Math.abs(inv.netAmount);
                    }

                    String partnerLabel = (inv.partnerName != null && !inv.partnerName.trim().isEmpty())
                            ? app.getString(R.string.activity_partner_prefix, inv.partnerName)
                            : app.getString(R.string.cash_customer);

                    combined.add(new ActivityItem(inv.id, type, title, partnerLabel, inv.date, signedAmount, ActivityItem.STATUS_COMPLETED));
                }
            }

            List<RecentVoucherRow> vouchers = dashboardDao.getRecentVouchersSync(10);
            if (vouchers != null) {
                for (RecentVoucherRow v : vouchers) {
                    String num = v.voucherNumber != null ? v.voucherNumber : "";
                    boolean isReceipt = "RECEIPT".equals(v.type);
                    String title = app.getString(isReceipt ? R.string.activity_receipt_voucher : R.string.activity_payment_voucher, num);
                    int type = isReceipt ? ActivityItem.TYPE_RECEIPT : ActivityItem.TYPE_PAYMENT;
                    double signedAmount = isReceipt ? Math.abs(v.amount) : -Math.abs(v.amount);

                    String desc;
                    if (v.partnerName != null && !v.partnerName.trim().isEmpty()) {
                        desc = app.getString(R.string.activity_partner_prefix, v.partnerName);
                    } else if (v.accountName != null && !v.accountName.trim().isEmpty()) {
                        desc = app.getString(R.string.activity_account_prefix, v.accountName);
                    } else if (v.description != null && !v.description.trim().isEmpty()) {
                        desc = v.description;
                    } else {
                        desc = app.getString(R.string.cash_box);
                    }

                    combined.add(new ActivityItem(v.id, type, title, desc, v.date, signedAmount, ActivityItem.STATUS_COMPLETED));
                }
            }

            Collections.sort(combined, (a, b) -> Long.compare(b.timestamp, a.timestamp));
            if (combined.size() > 10) {
                combined = new ArrayList<>(combined.subList(0, 10));
            }
            recentActivities.postValue(combined);
        });
    }

    public void setChartPeriod(int period) {
        chartPeriod.setValue(period);
        loadRealChartData();
    }

    // --- Public Getters ---
    public LiveData<Double> getTotalSales() { return totalSales; }
    public LiveData<Double> getTotalCashIn() { return totalCashIn; }
    public LiveData<ProfitLossData> getProfitLossData() { return profitLossData; }
    public LiveData<Double> getCurrentCashBalance() { return currentCashBalance; }
    public LiveData<Integer> getLowStockCount() { return lowStockCount; }
    public LiveData<Integer> getInvoiceCount() { return invoiceCount; }
    public LiveData<List<AppNotification>> getNotifications() { return notifications; }
    public LiveData<List<StatsCardAdapter.StatsCardData>> getStatsCardsData() { return statsCardsData; }
    public LiveData<List<ActivityItem>> getRecentActivities() { return recentActivities; }
    public LiveData<List<ChartDataPoint>> getSalesChartData() { return salesChartData; }
    public LiveData<List<ChartDataPoint>> getProfitChartData() { return profitChartData; }
    public LiveData<Integer> getChartPeriod() { return chartPeriod; }

    // --- Filters ---
    public void setFilterToday() {
        activeFilterType = 0;
        dateRange.setValue(getStartEndTimes(0));
        refreshAllRealData();
    }

    public void setFilterWeek() {
        activeFilterType = 1;
        dateRange.setValue(getStartEndTimes(1));
        refreshAllRealData();
    }

    public void setFilterMonth() {
        activeFilterType = 2;
        dateRange.setValue(getStartEndTimes(2));
        refreshAllRealData();
    }

    public void refreshCurrentFilter() {
        dateRange.setValue(getStartEndTimes(activeFilterType));
        refreshAllRealData();
    }

    private Long[] getStartEndTimes(int type) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        long start = cal.getTimeInMillis();
        long end = System.currentTimeMillis();

        if (type == 1) {
            cal.set(Calendar.DAY_OF_WEEK, cal.getFirstDayOfWeek());
            start = cal.getTimeInMillis();
        } else if (type == 2) {
            cal.set(Calendar.DAY_OF_MONTH, 1);
            start = cal.getTimeInMillis();
        }
        return new Long[]{start, end};
    }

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
                    return R.color.icon_sales;
                case TYPE_PURCHASE:
                    return R.color.icon_purchases;
                case TYPE_PAYMENT:
                case TYPE_RECEIPT:
                    return R.color.icon_finance;
                default:
                    return R.color.primary_text_color;
            }
        }
    }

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
