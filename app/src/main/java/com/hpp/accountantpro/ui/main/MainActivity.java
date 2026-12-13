package com.hpp.accountantpro.ui.main;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityMainBinding;
import com.hpp.accountantpro.ui.accounts.AccountsActivity;
import com.hpp.accountantpro.ui.auth.LoginActivity;
import com.hpp.accountantpro.ui.inventory.AddProductActivity;
import com.hpp.accountantpro.ui.inventory.ProductListActivity;
import com.hpp.accountantpro.ui.main.nav.ExpandableDrawerAdapter;
import com.hpp.accountantpro.ui.main.nav.NavMenuItem;
import com.hpp.accountantpro.ui.partners.AddPartnerActivity;
import com.hpp.accountantpro.ui.purchases.PurchasesActivity;
import com.hpp.accountantpro.ui.reports.ReportsActivity;
import com.hpp.accountantpro.ui.sales.SalesActivity;
import com.hpp.accountantpro.ui.settings.SettingsActivity;
import com.hpp.accountantpro.ui.settings.UsersActivity;
import com.hpp.accountantpro.ui.vouchers.VoucherActivity;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends BasicActivity {

    private ActivityMainBinding binding;
    private MainViewModel viewModel;
    private User currentUser;
    private PrefsManager prefsManager;

    // Adapters for enhanced UI
    private StatsCardAdapter statsCardAdapter;
    private ActivityAdapter activityAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // 1. التحقق من الجلسة
        SessionManager session = SessionManager.getInstance(this);
        if (!session.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        currentUser = session.getCurrentUser();
        prefsManager = new PrefsManager(this);

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);

        // 2. إعداد القائمة الجانبية (Drawer)
        setupCustomDrawer();
        initFloatingToolbar(binding.mainCoordinator, binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.app_name), R.drawable.ic_menu,
                v -> binding.drawerLayout.openDrawer(GravityCompat.START));

        // 3. إعداد الداشبورد (البطاقات والرسم البياني)
        setupDashboard();

        // 4. إعداد مكونات الواجهة المحسنة
        if (binding.content.tvUserName != null && currentUser != null) {
            binding.content.tvUserName.setText(currentUser.fullName);
        }
        setupEnhancedDashboard();

        // 5. الأزرار السريعة
        setupQuickActions();
    }

    private void setupCustomDrawer() {
        // بناء القائمة بناءً على صلاحيات المستخدم
        List<NavMenuItem> menuItems = buildMenuBasedOnPermissions();

        ExpandableDrawerAdapter adapter = new ExpandableDrawerAdapter(this, menuItems, item -> {
            handleNavigation(item.actionId);
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });
        androidx.recyclerview.widget.RecyclerView rvDrawer = findViewById(R.id.rvDrawer);
        if (rvDrawer != null) {
            rvDrawer.setLayoutManager(new LinearLayoutManager(this));
            rvDrawer.setAdapter(adapter);
        }

        TextView tvUser = findViewById(R.id.tvHeaderName);
        if (tvUser != null && currentUser != null) {
            tvUser.setText(currentUser.fullName);
        }

        TextView tvRole = findViewById(R.id.tvHeaderRole);
        if (tvRole != null && currentUser != null) {
            tvRole.setText(currentUser.roleTitle);
        }
    }

    private List<NavMenuItem> buildMenuBasedOnPermissions() {
        List<NavMenuItem> list = new ArrayList<>();

        NavMenuItem accounts = new NavMenuItem(getString(R.string.menu_accounts), R.drawable.ic_account_tree, R.color.icon_accounts);
        accounts.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
        accounts.children.add(new NavMenuItem(getString(R.string.menu_customers_suppliers), "ACT_CUSTOMERS_LIST"));
        list.add(accounts);

        if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
            NavMenuItem sales = new NavMenuItem(getString(R.string.sales), R.drawable.ic_point_of_sale, R.color.icon_sales);
            sales.children.add(new NavMenuItem(getString(R.string.add_invoice), "ACT_POS"));
            sales.children.add(new NavMenuItem(getString(R.string.menu_sales_list), "ACT_SALES_LIST"));
            list.add(sales);
        }

        if (currentUser.canAccessPurchases || currentUser.isSuperAdmin) {
            NavMenuItem purchases = new NavMenuItem(getString(R.string.purchases), R.drawable.ic_shopping_cart, R.color.icon_purchases);
            purchases.children.add(new NavMenuItem(getString(R.string.add_invoice), "ACT_PURCHASE_NEW"));
            purchases.children.add(new NavMenuItem(getString(R.string.menu_purchases_list), "ACT_PURCHASE_LIST"));
            list.add(purchases);
        }

        if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
            NavMenuItem inventory = new NavMenuItem(getString(R.string.menu_items_warehouses), R.drawable.ic_inventory, R.color.icon_inventory);
            inventory.children.add(new NavMenuItem(getString(R.string.add_item), "ACT_ADD_PRODUCT"));
            inventory.children.add(new NavMenuItem(getString(R.string.manage_items), "ACT_PRODUCT_LIST"));
            list.add(inventory);
        }

        if (currentUser.canCreateReceipt || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
            NavMenuItem finance = new NavMenuItem(getString(R.string.menu_finance), R.drawable.ic_account_balance_wallet, R.color.icon_finance);
            finance.children.add(new NavMenuItem(getString(R.string.menu_receipt_payment_voucher), "ACT_VOUCHER"));
            if (currentUser.canViewCapital || currentUser.isSuperAdmin) {
                finance.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
            }
            list.add(finance);
        }

        if (currentUser.canViewReports || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.reports), R.drawable.ic_assessment, R.color.icon_reports, "ACT_REPORTS"));
        }

        if (currentUser.canAccessSettings || currentUser.isSuperAdmin) {
            NavMenuItem settings = new NavMenuItem(getString(R.string.settings), R.drawable.ic_settings, R.color.icon_settings);
            settings.children.add(new NavMenuItem(getString(R.string.general_settings), "ACT_SETTINGS"));
            settings.children.add(new NavMenuItem(getString(R.string.menu_users), "ACT_USERS"));
            list.add(settings);
        }

        list.add(new NavMenuItem(getString(R.string.app_language), R.drawable.ic_language, R.color.icon_language, "ACT_LANGUAGE"));
        list.add(new NavMenuItem(getString(R.string.app_theme), R.drawable.ic_theme, R.color.icon_theme, "ACT_THEME"));
        list.add(new NavMenuItem(getString(R.string.menu_logout), R.drawable.ic_logout, R.color.icon_danger, "ACT_LOGOUT"));

        return list;
    }

    private void handleNavigation(String actionId) {
        Intent intent = null;
        switch (actionId) {
            case "ACT_POS":
                intent = new Intent(this, SalesActivity.class);
                break;

            case "ACT_PURCHASE_NEW":
                intent = new Intent(this, PurchasesActivity.class);
                break;
            case "ACT_VOUCHER":
                intent = new Intent(this, VoucherActivity.class);
                break;
            case "ACT_CUSTOMERS_LIST":
                intent = new Intent(this, AddPartnerActivity.class);
                break;
            case "ACT_ACCOUNTS":
                intent = new Intent(this, AccountsActivity.class);
                break;
            case "ACT_ADD_PRODUCT":
                intent = new Intent(this, AddProductActivity.class);
                break;
            case "ACT_PRODUCT_LIST":
                intent = new Intent(this, ProductListActivity.class);
                break;
            case "ACT_REPORTS":
                intent = new Intent(this, ReportsActivity.class);
                break;
            case "ACT_SETTINGS":
                intent = new Intent(this, SettingsActivity.class);
                break;
            case "ACT_USERS":
                intent = new Intent(this, UsersActivity.class);
                break;
            case "ACT_LANGUAGE":
                showLanguagePickerDialog();
                return;
            case "ACT_THEME":
                showThemePickerDialog();
                return;
            case "ACT_LOGOUT":
                SessionManager.getInstance(this).logout();
                startActivity(new Intent(this, LoginActivity.class));
                finish();
                return;
            default:
                Toast.makeText(this, getString(R.string.msg_feature_under_dev, actionId), Toast.LENGTH_SHORT).show();
                return;
        }

        if (intent != null) startActivity(intent);
    }

    /**
     * إعداد لوحة التحكم الأساسية
     * تم تحديثه للعمل مع التخطيط المحسّن باستخدام RecyclerView
     */
    private void setupDashboard() {
        // مراقبة بيانات الرسم البياني للمقارنة
        viewModel.getSalesChartData().observe(this, dataPoints -> {
            if (dataPoints != null && !dataPoints.isEmpty()) {
                BarChart barChart = binding.content.chartSalesComparison;
                if (barChart != null) {
                    updateBarChartWithData(barChart, dataPoints);
                }
            }
        });

        // مراقبة بيانات الرسم البياني للأرباح
        viewModel.getProfitChartData().observe(this, dataPoints -> {
            if (dataPoints != null && !dataPoints.isEmpty()) {
                LineChart lineChart = binding.content.chartProfitTrend;
                if (lineChart != null) {
                    updateLineChartWithData(lineChart, dataPoints);
                }
            }
        });

        // الفلتر الزمني - استخدام chip_group_filter بدلاً من chipGroupFilter
        binding.content.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_today) viewModel.setFilterToday();
            else if (id == R.id.chip_week) viewModel.setFilterWeek();
            else if (id == R.id.chip_month) viewModel.setFilterMonth();
        });
    }

    /**
     * إعداد لوحة التحكم المحسنة
     */
    private void setupEnhancedDashboard() {
        // 1. إعداد بطاقات الإحصائيات
        setupStatsCards();

        // 2. إعداد قائمة النشاطات الأخيرة
        setupRecentActivities();

        // 3. إعداد الرسم البياني
        setupChart();

        // 4. إعداد أزرار تبديل الفترة للرسم البياني
        setupChartPeriodButtons();
    }

    /**
     * إعداد بطاقات الإحصائيات
     */
    private void setupStatsCards() {
        RecyclerView rvStatsCards = binding.content.rvStatsCards;
        if (rvStatsCards == null) return;

        statsCardAdapter = new StatsCardAdapter();
        statsCardAdapter.setPrefsManager(prefsManager);
        statsCardAdapter.setOnStatsClickListener(card -> {
            // معالجة النقر على البطاقة
            Toast.makeText(this, getString(R.string.msg_item_clicked, card.title), Toast.LENGTH_SHORT).show();
        });

        rvStatsCards.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        rvStatsCards.setAdapter(statsCardAdapter);

        // مراقبة بيانات البطاقات
        viewModel.getStatsCardsData().observe(this, cards -> {
            if (cards != null && !cards.isEmpty()) {
                statsCardAdapter.setCards(cards);
            }
        });

        // تحديث بيانات البطاقات من جميع مصادر البيانات الحقيقية
        viewModel.getTotalSales().observe(this, v -> updateStatsCardsData());
        viewModel.getProfitLossData().observe(this, v -> updateStatsCardsData());
        viewModel.getLowStockCount().observe(this, v -> updateStatsCardsData());
        viewModel.getInvoiceCount().observe(this, v -> updateStatsCardsData());
        viewModel.getCurrentCashBalance().observe(this, v -> updateStatsCardsData());
    }

    /**
     * إعداد قائمة النشاطات الأخيرة
     */
    private void setupRecentActivities() {
        RecyclerView rvRecentActivities = binding.content.rvRecentActivities;
        if (rvRecentActivities == null) return;

        activityAdapter = new ActivityAdapter((MainViewModel.ActivityItem activityItem) -> {
            // معالجة النقر على النشاط
            Toast.makeText(this, getString(R.string.msg_item_clicked, activityItem.title), Toast.LENGTH_SHORT).show();
        });

        rvRecentActivities.setLayoutManager(new LinearLayoutManager(this));
        rvRecentActivities.setAdapter(activityAdapter);

        // مراقبة النشاطات
        viewModel.getRecentActivities().observe(this, activities -> {
            if (activities != null) {
                activityAdapter.setActivities(activities);
            }
        });
    }

    /**
     * إعداد الرسم البياني
     */
    private void setupChart() {
        BarChart barChart = binding.content.chartSalesComparison;
        LineChart lineChart = binding.content.chartProfitTrend;

        // إعداد الرسم البياني للأعمدة
        if (barChart != null) {
            setupBarChart(barChart);
        }

        // إعداد الرسم البياني للخطوط
        if (lineChart != null) {
            setupLineChart(lineChart);
        }
    }

    /**
     * إعداد الرسم البياني للأعمدة
     */
    private void setupBarChart(BarChart chart) {
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawBarShadow(false);
        chart.setDrawValueAboveBar(true);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setAxisMinimum(0f);

        YAxis rightAxis = chart.getAxisRight();
        rightAxis.setEnabled(false);

        chart.getLegend().setEnabled(true);
    }

    /**
     * إعداد الرسم البياني للخطوط
     */
    private void setupLineChart(LineChart chart) {
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setAxisMinimum(0f);

        YAxis rightAxis = chart.getAxisRight();
        rightAxis.setEnabled(false);

        chart.getLegend().setEnabled(true);
    }

    /**
     * تحديث الرسم البياني للأعمدة بالبيانات
     */
    private void updateBarChartWithData(BarChart chart, List<MainViewModel.ChartDataPoint> dataPoints) {
        if (chart == null || dataPoints == null || dataPoints.isEmpty()) return;

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < dataPoints.size(); i++) {
            MainViewModel.ChartDataPoint point = dataPoints.get(i);
            entries.add(new BarEntry(i, (float) point.value));
            labels.add(point.label);
        }

        BarDataSet dataSet = new BarDataSet(entries, getString(R.string.sales));
        // استخدام getColor بدلاً من getColorList للتوافق مع جميع إصدارات Android
        dataSet.setColors(Arrays.asList(
                ContextCompat.getColor(this, R.color.colorPrimary),
                ContextCompat.getColor(this, R.color.colorSecondary),
                ContextCompat.getColor(this, R.color.colorSuccess)
        ));

        BarData barData = new BarData(dataSet);
        barData.setValueTextSize(10f);

        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.setData(barData);
        chart.invalidate();
    }

    /**
     * تحديث الرسم البياني للخطوط بالبيانات
     */
    private void updateLineChartWithData(LineChart chart, List<MainViewModel.ChartDataPoint> dataPoints) {
        if (chart == null || dataPoints == null || dataPoints.isEmpty()) return;

        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < dataPoints.size(); i++) {
            MainViewModel.ChartDataPoint point = dataPoints.get(i);
            entries.add(new Entry(i, (float) point.value));
            labels.add(point.label);
        }

        LineDataSet dataSet = new LineDataSet(entries, getString(R.string.profit));
        dataSet.setColor(ContextCompat.getColor(this, R.color.colorSuccess));
        dataSet.setCircleColor(ContextCompat.getColor(this, R.color.colorSuccess));
        dataSet.setLineWidth(2f);
        dataSet.setCircleRadius(4f);
        dataSet.setDrawCircleHole(true);
        dataSet.setCircleHoleRadius(2f);
        dataSet.setValueTextSize(10f);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(ContextCompat.getColor(this, R.color.colorSuccess));
        dataSet.setFillAlpha(50);

        LineData lineData = new LineData(dataSet);

        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.setData(lineData);
        chart.invalidate();
    }

    /**
     * إعداد أزرار تبديل الفترة للرسم البياني باستخدام الشرائح
     */
    private void setupChartPeriodButtons() {
        // استخدام ChipGroup بدلاً من أزرار منفصلة
        binding.content.chartPeriodGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;

            int checkedId = checkedIds.get(0);
            if (checkedId == R.id.chip_daily) {
                viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_DAILY);
            } else if (checkedId == R.id.chip_weekly) {
                viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_WEEKLY);
            } else if (checkedId == R.id.chip_monthly) {
                viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_MONTHLY);
            }
        });
    }

    /**
     * تحديث بيانات البطاقات الإحصائية
     */
    private void updateStatsCardsData() {
        // الحصول على القيم من مصادر البيانات
        Double sales = viewModel.getTotalSales().getValue();
        Double profit = 0.0;
        if (viewModel.getProfitLossData().getValue() != null) {
            profit = viewModel.getProfitLossData().getValue().netProfit();
        }
        Integer lowStock = viewModel.getLowStockCount().getValue();
        Integer invoiceCount = viewModel.getInvoiceCount().getValue();
        Double cashBalance = viewModel.getCurrentCashBalance().getValue();

        // تحديث البطاقات
        viewModel.updateStatsCardsValues(
                sales != null ? sales : 0,
                profit,
                lowStock != null ? lowStock : 0,
                invoiceCount != null ? invoiceCount : 0,
                cashBalance != null ? cashBalance : 0
        );
    }

    private void setupQuickActions() {
        // استخدام cardQuickSale بدلاً من btnQuickSale
        if (binding.content.cardQuickSale != null) {
            if (!currentUser.canOpenPOS && !currentUser.isSuperAdmin) {
                binding.content.cardQuickSale.setVisibility(View.GONE);
            } else {
                binding.content.cardQuickSale.setOnClickListener(v -> startActivity(new Intent(this, SalesActivity.class)));
            }
        }

        // استخدام cardQuickPurchase بدلاً من btnQuickPurchase
        if (binding.content.cardQuickPurchase != null) {
            binding.content.cardQuickPurchase.setOnClickListener(v -> {
                if (currentUser.canAddPurchaseInvoice || currentUser.isSuperAdmin) {
                    startActivity(new Intent(this, PurchasesActivity.class));
                } else {
                    Toast.makeText(this, getString(R.string.err_no_purchases_permission), Toast.LENGTH_SHORT).show();
                }
            });
        }

        binding.fabAdd.setOnClickListener(v -> {
            if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, AddProductActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });
    }
}