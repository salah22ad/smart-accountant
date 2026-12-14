package com.hpp.accountantpro.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.AppNotification;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityMainBinding;
import com.hpp.accountantpro.ui.accounts.AccountsActivity;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter;
import com.hpp.accountantpro.ui.auth.LoginActivity;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.inventory.AddProductActivity;
import com.hpp.accountantpro.ui.inventory.ProductListActivity;
import com.hpp.accountantpro.ui.main.nav.ExpandableDrawerAdapter;
import com.hpp.accountantpro.ui.main.nav.NavMenuItem;
import com.hpp.accountantpro.ui.partners.PartnersListActivity;
import com.hpp.accountantpro.ui.purchases.PurchasesActivity;
import com.hpp.accountantpro.ui.reports.ReportsActivity;
import com.hpp.accountantpro.ui.sales.SalesActivity;
import com.hpp.accountantpro.ui.settings.SettingsActivity;
import com.hpp.accountantpro.ui.settings.UsersActivity;
import com.hpp.accountantpro.ui.vouchers.VoucherActivity;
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

    private StatsCardAdapter statsCardAdapter;
    private ActivityAdapter activityAdapter;
    private boolean isPrivacyMode = false;
    private List<AppNotification> latestNotifications = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SessionManager session = SessionManager.getInstance(this);
        if (!session.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        currentUser = session.getCurrentUser();
        prefsManager = PrefsManager.getInstance(this);
        isPrivacyMode = prefsManager.getBoolean(PrefsManager.KEY_PRIVACY_MODE, false);

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);

        setupCustomDrawer();
        initFloatingToolbar(binding.mainCoordinator, binding.topBar.getRoot(), binding.bottomNav, binding.topBar.toolbar,
                getToolbarShopTitle(), R.drawable.ic_menu,
                v -> binding.drawerLayout.openDrawer(GravityCompat.START));
        setupBottomNavigation();

        if (binding.content.tvUserName != null && currentUser != null) {
            binding.content.tvUserName.setText(currentUser.fullName);
        }

        setupDashboard();
        setupEnhancedDashboard();
        setupQuickActions();
        setupPrivacyAndNotifications();
        setupDemoBanner();
        com.hpp.accountantpro.utils.CrashLogger.showPendingCrashIfAny(this);
        com.hpp.accountantpro.utils.GuidedTourHelper.showIfNeeded(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && binding.bottomNav != null) {
            binding.bottomNav.setSelectedItemId(R.id.nav_home);
        }
        if (viewModel != null) {
            viewModel.refreshCurrentFilter();
        }
    }

    private void setupCustomDrawer() {
        List<NavMenuItem> menuItems = buildMenuBasedOnPermissions();
        ExpandableDrawerAdapter adapter = new ExpandableDrawerAdapter(this, menuItems, item -> {
            handleNavigation(item.actionId);
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });
        RecyclerView rvDrawer = findViewById(R.id.rvDrawer);
        if (rvDrawer != null) {
            rvDrawer.setLayoutManager(new LinearLayoutManager(this));
            rvDrawer.setAdapter(adapter);
        }

        TextView tvUser = findViewById(R.id.tvHeaderName);
        if (tvUser != null && currentUser != null) tvUser.setText(currentUser.fullName);
        TextView tvRole = findViewById(R.id.tvHeaderRole);
        if (tvRole != null && currentUser != null) tvRole.setText(currentUser.roleTitle);
    }

    private List<NavMenuItem> buildMenuBasedOnPermissions() {
        List<NavMenuItem> list = new ArrayList<>();

        boolean advancedMode = isAdvancedMode(this);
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
            if (advancedMode && (currentUser.canViewCapital || currentUser.isSuperAdmin)) {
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

        list.add(new NavMenuItem(getString(R.string.experience_mode_title), R.drawable.ic_account_tree, R.color.icon_accounts, "ACT_EXPERIENCE_MODE"));
        list.add(new NavMenuItem(getString(R.string.app_language), R.drawable.ic_language, R.color.icon_language, "ACT_LANGUAGE"));
        list.add(new NavMenuItem(getString(R.string.app_theme), R.drawable.ic_theme, R.color.icon_theme, "ACT_THEME"));
        list.add(new NavMenuItem(getString(R.string.menu_logout), R.drawable.ic_logout, R.color.icon_danger, "ACT_LOGOUT"));

        return list;
    }

    private void handleNavigation(String actionId) {
        Intent intent = null;
        switch (actionId) {
            case "ACT_POS":
            case "ACT_SALES_LIST":
                intent = new Intent(this, SalesActivity.class);
                break;
            case "ACT_PURCHASE_NEW":
            case "ACT_PURCHASE_LIST":
                intent = new Intent(this, PurchasesActivity.class);
                break;
            case "ACT_VOUCHER":
                intent = new Intent(this, VoucherActivity.class);
                break;
            case "ACT_CUSTOMERS_LIST":
                intent = new Intent(this, PartnersListActivity.class);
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
            case "ACT_EXPERIENCE_MODE":
                showExperienceModeDialog();
                return;
            case "ACT_LANGUAGE":
                showLanguagePickerDialog();
                return;
            case "ACT_THEME":
                showThemePickerDialog();
                return;
            case "ACT_LOGOUT":
                try { com.google.firebase.auth.FirebaseAuth.getInstance().signOut(); } catch (Throwable ignored) {}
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

    private void setupPrivacyAndNotifications() {
        updatePrivacyIcon();
        if (binding.content.ivPrivacyToggle != null) {
            binding.content.ivPrivacyToggle.setOnClickListener(v -> {
                isPrivacyMode = !isPrivacyMode;
                prefsManager.saveBoolean(PrefsManager.KEY_PRIVACY_MODE, isPrivacyMode);
                updatePrivacyIcon();
                if (statsCardAdapter != null) statsCardAdapter.setPrivacyMode(isPrivacyMode);
                if (activityAdapter != null) activityAdapter.setPrivacyMode(isPrivacyMode);
                updateBarChartWithData(binding.content.chartSalesComparison, viewModel.getSalesChartData().getValue());
                updateLineChartWithData(binding.content.chartProfitTrend, viewModel.getProfitChartData().getValue());
                Toast.makeText(this, getString(isPrivacyMode ? R.string.privacy_mode_on : R.string.privacy_mode_off), Toast.LENGTH_SHORT).show();
            });
        }

        viewModel.getNotifications().observe(this, list ->
                latestNotifications = list != null ? list : new ArrayList<>());

        if (binding.content.ivNotifications != null) {
            binding.content.ivNotifications.setOnClickListener(v -> showNotificationsDialog());
        }

        if (binding.content.btnSeeAll != null) {
            binding.content.btnSeeAll.setOnClickListener(v ->
                    startActivity(new Intent(this, ReportsActivity.class)));
        }
    }

    private void updatePrivacyIcon() {
        if (binding.content.ivPrivacyToggle != null) {
            binding.content.ivPrivacyToggle.setImageResource(
                    isPrivacyMode ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
        }
    }

    private void showNotificationsDialog() {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.notifications)
                .setIcon(R.drawable.ic_notifications)
                .setPositiveButton(R.string.close, null);

        if (latestNotifications == null || latestNotifications.isEmpty()) {
            builder.setMessage(R.string.no_notifications);
        } else {
            int count = Math.min(latestNotifications.size(), 10);
            String[] items = new String[count];
            for (int i = 0; i < count; i++) {
                AppNotification n = latestNotifications.get(i);
                items[i] = n.title + "\n" + n.message;
            }
            builder.setItems(items, null);
        }
        builder.show();
    }

    private void setupDashboard() {
        viewModel.getSalesChartData().observe(this, dataPoints ->
                updateBarChartWithData(binding.content.chartSalesComparison, dataPoints));

        viewModel.getProfitChartData().observe(this, dataPoints ->
                updateLineChartWithData(binding.content.chartProfitTrend, dataPoints));

        binding.content.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_today) viewModel.setFilterToday();
            else if (id == R.id.chip_week) viewModel.setFilterWeek();
            else if (id == R.id.chip_month) viewModel.setFilterMonth();
        });
    }

    private void setupEnhancedDashboard() {
        setupStatsCards();
        setupRecentActivities();
        setupChart();
        setupChartPeriodButtons();
    }

    private void setupStatsCards() {
        RecyclerView rvStatsCards = binding.content.rvStatsCards;
        if (rvStatsCards == null) return;

        statsCardAdapter = new StatsCardAdapter();
        statsCardAdapter.setPrefsManager(prefsManager);
        statsCardAdapter.setPrivacyMode(isPrivacyMode);
        statsCardAdapter.setOnStatsClickListener(card -> {
            switch (card.id) {
                case "sales":
                case "orders":
                    startActivity(new Intent(this, SalesActivity.class));
                    break;
                case "profit":
                    startActivity(new Intent(this, ReportsActivity.class));
                    break;
                case "inventory":
                    startActivity(new Intent(this, ProductListActivity.class));
                    break;
                case "cash":
                    startActivity(new Intent(this, VoucherActivity.class));
                    break;
            }
        });

        rvStatsCards.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvStatsCards.setAdapter(statsCardAdapter);

        viewModel.getStatsCardsData().observe(this, cards -> {
            if (cards != null && !cards.isEmpty()) {
                statsCardAdapter.setCards(cards);
            }
        });

        viewModel.getTotalSales().observe(this, v -> updateStatsCardsData());
        viewModel.getProfitLossData().observe(this, v -> updateStatsCardsData());
        viewModel.getLowStockCount().observe(this, v -> updateStatsCardsData());
        viewModel.getInvoiceCount().observe(this, v -> updateStatsCardsData());
        viewModel.getCurrentCashBalance().observe(this, v -> updateStatsCardsData());
    }

    private void setupRecentActivities() {
        RecyclerView rvRecentActivities = binding.content.rvRecentActivities;
        if (rvRecentActivities == null) return;

        activityAdapter = new ActivityAdapter(activityItem -> {
            if (activityItem.type == MainViewModel.ActivityItem.TYPE_INVOICE) {
                startActivity(new Intent(this, SalesActivity.class));
            } else if (activityItem.type == MainViewModel.ActivityItem.TYPE_PURCHASE) {
                startActivity(new Intent(this, PurchasesActivity.class));
            } else {
                startActivity(new Intent(this, VoucherActivity.class));
            }
        });
        activityAdapter.setPrivacyMode(isPrivacyMode);

        rvRecentActivities.setLayoutManager(new LinearLayoutManager(this));
        rvRecentActivities.setAdapter(activityAdapter);

        viewModel.getRecentActivities().observe(this, activities -> {
            boolean empty = (activities == null || activities.isEmpty());
            activityAdapter.setActivities(activities);
            if (binding.content.tvNoActivities != null) {
                binding.content.tvNoActivities.setVisibility(empty ? View.VISIBLE : View.GONE);
            }
            rvRecentActivities.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
    }

    private void setupChart() {
        if (binding.content.chartSalesComparison != null) {
            setupBarChart(binding.content.chartSalesComparison);
        }
        if (binding.content.chartProfitTrend != null) {
            setupLineChart(binding.content.chartProfitTrend);
        }
    }

    private void setupBarChart(BarChart chart) {
        int textColor = ContextCompat.getColor(this, R.color.primary_text_color);
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawBarShadow(false);
        chart.setDrawValueAboveBar(true);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);
        chart.setNoDataText(getString(R.string.no_chart_data));
        chart.setNoDataTextColor(ContextCompat.getColor(this, R.color.secondary_text_color));

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(textColor);

        chart.getAxisRight().setEnabled(false);
        chart.getLegend().setEnabled(true);
        chart.getLegend().setTextColor(textColor);
    }

    private void setupLineChart(LineChart chart) {
        int textColor = ContextCompat.getColor(this, R.color.primary_text_color);
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);
        chart.setNoDataText(getString(R.string.no_chart_data));
        chart.setNoDataTextColor(ContextCompat.getColor(this, R.color.secondary_text_color));

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setTextColor(textColor);

        chart.getAxisRight().setEnabled(false);
        chart.getLegend().setEnabled(true);
        chart.getLegend().setTextColor(textColor);
    }

    private void updateBarChartWithData(BarChart chart, List<MainViewModel.ChartDataPoint> dataPoints) {
        if (chart == null) return;
        if (dataPoints == null || dataPoints.isEmpty()) {
            chart.clear();
            chart.invalidate();
            return;
        }

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < dataPoints.size(); i++) {
            MainViewModel.ChartDataPoint point = dataPoints.get(i);
            entries.add(new BarEntry(i, (float) point.value));
            labels.add(point.label);
        }

        BarDataSet dataSet = new BarDataSet(entries, getString(R.string.sales));
        dataSet.setColors(Arrays.asList(
                ContextCompat.getColor(this, R.color.colorPrimary),
                ContextCompat.getColor(this, R.color.icon_purchases),
                ContextCompat.getColor(this, R.color.colorSuccess)
        ));
        dataSet.setValueTextColor(ContextCompat.getColor(this, R.color.primary_text_color));
        dataSet.setDrawValues(!isPrivacyMode);

        BarData barData = new BarData(dataSet);
        barData.setValueTextSize(10f);

        chart.getAxisLeft().setDrawLabels(!isPrivacyMode);
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.setData(barData);
        chart.invalidate();
    }

    private void updateLineChartWithData(LineChart chart, List<MainViewModel.ChartDataPoint> dataPoints) {
        if (chart == null) return;
        if (dataPoints == null || dataPoints.isEmpty()) {
            chart.clear();
            chart.invalidate();
            return;
        }

        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < dataPoints.size(); i++) {
            MainViewModel.ChartDataPoint point = dataPoints.get(i);
            entries.add(new Entry(i, (float) point.value));
            labels.add(point.label);
        }

        LineDataSet dataSet = new LineDataSet(entries, getString(R.string.profit));
        int profitColor = ContextCompat.getColor(this, R.color.colorSuccess);
        dataSet.setColor(profitColor);
        dataSet.setCircleColor(profitColor);
        dataSet.setLineWidth(2f);
        dataSet.setCircleRadius(4f);
        dataSet.setDrawCircleHole(true);
        dataSet.setCircleHoleRadius(2f);
        dataSet.setValueTextSize(10f);
        dataSet.setValueTextColor(ContextCompat.getColor(this, R.color.primary_text_color));
        dataSet.setDrawValues(!isPrivacyMode);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(profitColor);
        dataSet.setFillAlpha(45);

        LineData lineData = new LineData(dataSet);
        chart.getAxisLeft().setDrawLabels(!isPrivacyMode);
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.setData(lineData);
        chart.invalidate();
    }

    private void setupChartPeriodButtons() {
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

    private void updateStatsCardsData() {
        Double sales = viewModel.getTotalSales().getValue();
        double profit = viewModel.getProfitLossData().getValue() != null
                ? viewModel.getProfitLossData().getValue().netProfit() : 0.0;
        Integer lowStock = viewModel.getLowStockCount().getValue();
        Integer invoiceCount = viewModel.getInvoiceCount().getValue();
        Double cashBalance = viewModel.getCurrentCashBalance().getValue();

        viewModel.updateStatsCardsValues(
                sales != null ? sales : 0.0,
                profit,
                lowStock != null ? lowStock : 0,
                invoiceCount != null ? invoiceCount : 0,
                cashBalance != null ? cashBalance : 0.0
        );
    }

    private void setupQuickActions() {
        if (binding.content.cardQuickSale != null) {
            if (!currentUser.canOpenPOS && !currentUser.isSuperAdmin) {
                binding.content.cardQuickSale.setVisibility(View.GONE);
            } else {
                binding.content.cardQuickSale.setOnClickListener(v -> startActivity(new Intent(this, SalesActivity.class)));
            }
        }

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

    private void setupBottomNavigation() {
        if (binding.bottomNav == null) return;
        binding.bottomNav.setSelectedItemId(R.id.nav_home);
        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                if (binding.mainScrollView != null) {
                    binding.mainScrollView.smoothScrollTo(0, 0);
                }
                return true;
            } else if (id == R.id.nav_sales) {
                if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
                    startActivity(new Intent(this, SalesActivity.class));
                } else {
                    Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                }
                return true;
            } else if (id == R.id.nav_products) {
                if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
                    startActivity(new Intent(this, ProductListActivity.class));
                } else {
                    Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                }
                return true;
            } else if (id == R.id.nav_reports) {
                if (currentUser.canViewReports || currentUser.isSuperAdmin) {
                    startActivity(new Intent(this, ReportsActivity.class));
                } else {
                    Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            return false;
        });
    }


    private String getToolbarShopTitle() {
        String shopName = prefsManager != null ? prefsManager.getString(PrefsManager.KEY_SHOP_NAME_AR, "").trim() : "";
        return !shopName.isEmpty() ? shopName : getString(R.string.app_name);
    }

    private void setupDemoBanner() {
        if (binding.content.cardDemoBanner == null) return;
        boolean isDemo = prefsManager.getBoolean(PrefsManager.KEY_IS_DEMO_MODE, false);
        binding.content.cardDemoBanner.setVisibility(isDemo ? View.VISIBLE : View.GONE);
        if (binding.content.btnClearDemoData != null) {
            binding.content.btnClearDemoData.setOnClickListener(v ->
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.confirm_clear_demo_title)
                            .setMessage(R.string.confirm_clear_demo_msg)
                            .setPositiveButton(R.string.btn_clear_demo_data, (d, w) ->
                                    java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                                        com.hpp.accountantpro.utils.DemoDataSeeder.clearDemoDataSync(this);
                                        runOnUiThread(() -> {
                                            binding.content.cardDemoBanner.setVisibility(View.GONE);
                                            Toast.makeText(this, getString(R.string.msg_demo_cleared), Toast.LENGTH_LONG).show();
                                            if (viewModel != null) viewModel.refreshCurrentFilter();
                                        });
                                    }))
                            .setNegativeButton(R.string.cancel, null)
                            .show());
        }
    }

}
