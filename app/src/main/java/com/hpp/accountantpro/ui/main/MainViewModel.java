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
import com.hpp.accountantpro.utils.StockAuditHelper;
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
    private final MutableLiveData<Long> expiryWindow=new MutableLiveData<>();
    private final LiveData<Integer> expiringProductsCount;
    final LiveData<com.hpp.accountantpro.utils.ExpiryNotice> expiryNotice;

    public void refreshExpiry(){
        long threshold=StockAuditHelper.expiryThresholdMillis(System.currentTimeMillis(),
                StockAuditHelper.warningDays(getApplication()));
        expiryWindow.setValue(threshold);
    }
    private final LiveData<ProfitLossData> profitLossData;
    private final LiveData<Integer> invoiceCount;
    private final LiveData<List<AppNotification>> notifications;

    private final MutableLiveData<List<StatsCardAdapter.StatsCardData>> statsCardsData = new MutableLiveData<>();
    private final MutableLiveData<List<ActivityItem>> recentActivities = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChartDataPoint>> salesChartData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ChartDataPoint>> profitChartData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<ChartBundle> chartBundle = new MutableLiveData<>(new ChartBundle(new ArrayList<>(), new ArrayList<>()));

    public static final int CHART_PERIOD_DAILY = 0;
    public static final int CHART_PERIOD_WEEKLY = 1;
    public static final int CHART_PERIOD_MONTHLY = 2;
    private final MutableLiveData<Integer> chartPeriod = new MutableLiveData<>(CHART_PERIOD_DAILY);

    // أحدث القيم المخزنة بتزامن آمن لمنع التضارب بين الخيط الرئيسي والخيط الخلفي
    private volatile double cachedSales = 0.0;
    private volatile double cachedProfit = 0.0;
    private volatile int cachedLowStock = 0;
    private volatile int cachedOrders = 0;
    private volatile double cachedCashBalance = 0.0;

    private volatile double salesChangePct = 0.0;
    private volatile double profitChangePct = 0.0;
    private volatile double ordersChangePct = 0.0;
    private int activeFilterType = 0; // 0=Today, 1=Week, 2=Month

    public final User currentUser;

    public static class ChartBundle {
        public final List<ChartDataPoint> salesPoints;
        public final List<ChartDataPoint> profitPoints;

        public ChartBundle(List<ChartDataPoint> salesPoints, List<ChartDataPoint> profitPoints) {
            this.salesPoints = salesPoints != null ? salesPoints : new ArrayList<>();
            this.profitPoints = profitPoints != null ? profitPoints : new ArrayList<>();
        }
    }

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
        expiryNotice=Transformations.switchMap(expiryWindow,threshold->{
            var actor=SessionManager.getInstance(getApplication()).getCurrentUser();
            if(!com.hpp.accountantpro.utils.ExpiryNotice.allowed(actor))
                return new MutableLiveData<>(new com.hpp.accountantpro.utils.ExpiryNotice(
                        java.util.Collections.emptyList(),actor));
            return Transformations.map(dashboardDao.expiryAlerts(threshold,StockAuditHelper.scope(actor),
                    StockAuditHelper.warningDays(getApplication())),rows->
                    new com.hpp.accountantpro.utils.ExpiryNotice(rows,actor));
        });
        expiringProductsCount=Transformations.map(expiryNotice,notice->notice.count);
        refreshExpiry();
        notifications = notificationDao.getAllNotifications();

        publishStatsCardsSnapshot();
        setFilterToday();
    }

    public LiveData<Integer> getExpiringProductsCount() {
        return expiringProductsCount;
    }

    public synchronized void updateStatsCardsValues(Double sales, Double profit, Integer lowStock, Integer orders, Double cashBalance) {
        if (sales != null) cachedSales = sales;
        if (profit != null) cachedProfit = profit;
        if (lowStock != null) cachedLowStock = lowStock;
        if (orders != null) cachedOrders = orders;
        if (cashBalance != null) cachedCashBalance = cashBalance;
        publishStatsCardsSnapshot();
    }

    private android.content.Context localizedContext() {
        return com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(getApplication());
    }

    private synchronized void publishStatsCardsSnapshot() {
        boolean advanced = com.hpp.accountantpro.ui.base.BasicActivity.isAdvancedMode(getApplication());
        List<StatsCardAdapter.StatsCardData> cards = new ArrayList<>(5);

        cards.add(new StatsCardAdapter.StatsCardData(
                "sales", advanced ? R.string.total_sales : R.string.easy_sales, cachedSales,
                R.drawable.ic_trending_up, salesChangePct, salesChangePct >= 0, StatsCardAdapter.CardType.CURRENCY));
        cards.add(new StatsCardAdapter.StatsCardData(
                "profit", advanced ? R.string.total_profit : R.string.easy_profit, cachedProfit,
                R.drawable.ic_monetization_on, profitChangePct, profitChangePct >= 0, StatsCardAdapter.CardType.CURRENCY));
        cards.add(new StatsCardAdapter.StatsCardData(
                "inventory", R.string.low_stock_count, cachedLowStock,
                R.drawable.ic_inventory, 0.0, false, StatsCardAdapter.CardType.COUNT));
        cards.add(new StatsCardAdapter.StatsCardData(
                "orders", R.string.today_orders, cachedOrders,
                R.drawable.ic_receipt, ordersChangePct, ordersChangePct >= 0, StatsCardAdapter.CardType.COUNT));
        cards.add(new StatsCardAdapter.StatsCardData(
                "cash", advanced ? R.string.cash_balance : R.string.easy_cash, cachedCashBalance,
                R.drawable.ic_account_balance_wallet, 0.0, true, StatsCardAdapter.CardType.CURRENCY));

        statsCardsData.postValue(cards);
    }

    public String formatStatsCardValue(StatsCardAdapter.StatsCardData card) {
        if (card.cardType == StatsCardAdapter.CardType.CURRENCY) {
            return UIHelper.formatCurrency(card.value, prefsManager);
        }
        return String.format(Locale.US, "%d", (int) Math.round(card.value));
    }

    public void refreshAllRealData() {
        if (com.hpp.accountantpro.utils.StaffReports.category(currentUser) != 0) {
            loadRealChartData();
            if (com.hpp.accountantpro.utils.StaffReports.allowed(currentUser))
                executor.execute(() -> recentActivities.postValue(buildActivities(0,10)));
            return;
        }
        loadPeriodComparisonMetrics();
        loadRealChartData();
        loadRealRecentActivities();
    }

    private void loadPeriodComparisonMetrics() {
        Long[] range = dateRange.getValue();
        if (range == null) return;
        long start = range[0];
        long end = range[1];
        long duration = Math.max(86400000L, (end - start) + 1L);
        long prevStart = start - duration;
        long prevEnd = start - 1L;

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

            updateStatsCardsValues(curSales, curProfit, null, curOrders, null);
        });
    }

    private double calcChangePercent(double current, double previous) {
        if (Math.abs(previous) < 0.01) {
            return 0.0;
        }
        return ((current - previous) / Math.abs(previous)) * 100.0;
    }

    private final java.util.concurrent.atomic.AtomicInteger chartRequest = new java.util.concurrent.atomic.AtomicInteger();

    private void loadRealChartData() {
        int request = chartRequest.incrementAndGet();
        boolean personal = com.hpp.accountantpro.utils.StaffReports.category(currentUser) != 0;
        int period = chartPeriod.getValue() != null ? chartPeriod.getValue() : CHART_PERIOD_DAILY;
        executor.execute(() -> {
            android.content.Context app = localizedContext();
            long end = getEndOfTodayMillis();
            long start;

            List<ChartDataPoint> salesPoints = new ArrayList<>();
            List<ChartDataPoint> profitPoints = new ArrayList<>();

            if (period == CHART_PERIOD_DAILY) {
                start = getStartOfTodayMillis();
                List<InvoiceChartRow> rows = personal ? dashboardDao.personalRows(currentUser, start, end, currentUser.requireShiftOpening) : dashboardDao.getChartInvoicesSync(start, end);
                if (rows != null && !rows.isEmpty()) {
                    double[] revBuckets = new double[6];
                    double[] profBuckets = new double[6];
                    String[] labels = {"00-04", "04-08", "08-12", "12-16", "16-20", "20-24"};
                    Calendar rowCal = Calendar.getInstance();
                    for (InvoiceChartRow r : rows) {
                        rowCal.setTimeInMillis(r.date);
                        int idx = Math.min(5, Math.max(0, rowCal.get(Calendar.HOUR_OF_DAY) / 4));
                        revBuckets[idx] += r.revenue;
                        profBuckets[idx] += personal ? r.cost : r.profit;
                    }
                    for (int i = 0; i < 6; i++) {
                        salesPoints.add(new ChartDataPoint(labels[i], revBuckets[i]));
                        profitPoints.add(new ChartDataPoint(labels[i], profBuckets[i]));
                    }
                }
            } else if (period == CHART_PERIOD_WEEKLY) {
                Calendar cal = Calendar.getInstance();
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                cal.add(Calendar.DAY_OF_YEAR, -6);
                start = cal.getTimeInMillis();

                List<InvoiceChartRow> rows = personal ? dashboardDao.personalRows(currentUser, start, end, false) : dashboardDao.getChartInvoicesSync(start, end);
                if (rows != null && !rows.isEmpty()) {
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
                            profBuckets[idx] += personal ? r.cost : r.profit;
                        }
                    }
                    for (int i = 0; i < 7; i++) {
                        salesPoints.add(new ChartDataPoint(labels[i], revBuckets[i]));
                        profitPoints.add(new ChartDataPoint(labels[i], profBuckets[i]));
                    }
                }
            } else {
                start = getStartOfMonthMillis();
                List<InvoiceChartRow> rows = personal ? dashboardDao.personalRows(currentUser, start, end, false) : dashboardDao.getChartInvoicesSync(start, end);
                if (rows != null && !rows.isEmpty()) {
                    double[] revBuckets = new double[5];
                    double[] profBuckets = new double[5];
                    Calendar rowCal = Calendar.getInstance();
                    for (InvoiceChartRow r : rows) {
                        rowCal.setTimeInMillis(r.date);
                        int dayOfMonth = rowCal.get(Calendar.DAY_OF_MONTH);
                        int idx = Math.min(4, Math.max(0, (dayOfMonth - 1) / 7));
                        revBuckets[idx] += r.revenue;
                        profBuckets[idx] += personal ? r.cost : r.profit;
                    }
                    for (int i = 0; i < 5; i++) {
                        String label = String.format(Locale.US, "W%d", i + 1);
                        salesPoints.add(new ChartDataPoint(label, revBuckets[i]));
                        profitPoints.add(new ChartDataPoint(label, profBuckets[i]));
                    }
                }
            }

            if (request != chartRequest.get()) return;
            salesChartData.postValue(salesPoints);
            profitChartData.postValue(profitPoints);
            chartBundle.postValue(new ChartBundle(salesPoints, profitPoints));
        });
    }

    private void loadRealRecentActivities() {
        executor.execute(() -> {
            long shiftFloorMillis = 0L;
            if (activeFilterType == 0) {
                long todayStart = getStartOfTodayMillis();
                long lastClose = prefsManager.getLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_TIME, 0L);
                long now = System.currentTimeMillis();
                shiftFloorMillis = (lastClose > todayStart && lastClose <= now) ? lastClose : todayStart;
            }
            List<ActivityItem> combined = buildActivities(shiftFloorMillis, 50);
            if (combined.size() > 10) {
                combined = new ArrayList<>(combined.subList(0, 10));
            }
            recentActivities.postValue(combined);
        });
    }

    public void loadHistory(java.util.function.Consumer<List<ActivityItem>> callback) {
        executor.execute(() -> {
            List<ActivityItem> rows = buildActivities(0, -1);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> callback.accept(rows));
        });
    }

    private List<ActivityItem> buildActivities(long shiftFloorMillis, int limit) {
        android.content.Context app = localizedContext();
        List<ActivityItem> combined = new ArrayList<>();

        int category = com.hpp.accountantpro.utils.StaffReports.category(currentUser);
        boolean own = category != 0;
        boolean openOnly = own && currentUser.requireShiftOpening && limit>0;
        if (category==3) {
            String store = currentUser.defaultStoreId;
            for (var stock : dashboardDao.recentStock(currentUser.id,
                    store==null || store.trim().isEmpty()?null:store,openOnly,limit)) {
                String name = app.getString(stock.amount<0 ? R.string.ops_out : R.string.ops_in)+" · "+stock.name;
                combined.add(new ActivityItem(null,ActivityItem.TYPE_STOCK,name,
                        stock.document==null?app.getString(R.string.ops_stock):stock.document,stock.atMs,stock.amount));
            }
            return combined;
        }
        if (own && !"CASHIER".equals(currentUser.roleCode)) return combined;
        List<RecentInvoiceRow> invoices = own ? dashboardDao.getOwnRecentInvoicesSync(limit,currentUser.id,openOnly)
                : dashboardDao.getRecentInvoicesSync(limit);
        if (invoices != null) {
            for (RecentInvoiceRow inv : invoices) {
                if (own && !"SALES".equals(inv.type) && !"SALES_RETURN".equals(inv.type)) continue;
                if (shiftFloorMillis > 0L && inv.date < shiftFloorMillis) continue;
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

                int fallbackPartnerRes = ("PURCHASE".equals(inv.type) || "PURCHASE_RETURN".equals(inv.type))
                        ? R.string.cash_supplier
                        : R.string.cash_customer;
                String partnerLabel = (inv.partnerName != null && !inv.partnerName.trim().isEmpty())
                        ? app.getString(R.string.activity_partner_prefix, inv.partnerName)
                        : app.getString(fallbackPartnerRes);

                ActivityItem item = new ActivityItem(inv.id, type, title, partnerLabel, inv.date, signedAmount, ActivityItem.STATUS_COMPLETED);
                item.isReturn = "SALES_RETURN".equals(inv.type) || "PURCHASE_RETURN".equals(inv.type);
                combined.add(item);
            }
        }

        List<RecentVoucherRow> vouchers = own ? dashboardDao.getOwnRecentVouchersSync(limit,currentUser.id,openOnly)
                : dashboardDao.getRecentVouchersSync(limit);
        if (vouchers != null) {
            for (RecentVoucherRow v : vouchers) {
                if (shiftFloorMillis > 0L && v.date < shiftFloorMillis) continue;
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
        return limit>0 && combined.size()>limit ? new ArrayList<>(combined.subList(0,limit)) : combined;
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
    public LiveData<ChartBundle> getChartBundle() { return chartBundle; }
    public LiveData<Integer> getChartPeriod() { return chartPeriod; }
    public Long[] getActiveDateRange() { return dateRange.getValue(); }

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

    public static long getStartOfTodayMillis() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public static long getEndOfTodayMillis() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        return cal.getTimeInMillis();
    }

    public static long getStartOfWeekSafeMillis() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        int firstDay = cal.getFirstDayOfWeek();
        int guard = 0;
        while (cal.get(Calendar.DAY_OF_WEEK) != firstDay && guard < 7) {
            cal.add(Calendar.DAY_OF_YEAR, -1);
            guard++;
        }
        return cal.getTimeInMillis();
    }

    public static long getStartOfMonthMillis() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private Long[] getStartEndTimes(int type) {
        long end = getEndOfTodayMillis();
        long start;
        if (type == 1) {
            start = getStartOfWeekSafeMillis();
        } else if (type == 2) {
            start = getStartOfMonthMillis();
        } else {
            start = getStartOfTodayMillis();
        }
        return new Long[]{start, end};
    }

    public static class ActivityItem {
        public boolean isReturn;
        public static final int TYPE_INVOICE = 1;
        public static final int TYPE_PAYMENT = 2;
        public static final int TYPE_PURCHASE = 3;
        public static final int TYPE_RECEIPT = 4;
        public static final int TYPE_STOCK = 5;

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
                case TYPE_STOCK: return R.drawable.ic_inventory;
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
