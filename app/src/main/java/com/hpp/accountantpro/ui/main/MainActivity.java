package com.hpp.accountantpro.ui.main;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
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
import com.hpp.accountantpro.ui.onboarding.OnboardingActivity;
import com.hpp.accountantpro.ui.partners.PartnersListActivity;
import com.hpp.accountantpro.ui.purchases.PurchasesActivity;
import com.hpp.accountantpro.ui.reports.ReportsActivity;
import com.hpp.accountantpro.ui.sales.SalesActivity;
import com.hpp.accountantpro.ui.settings.SettingsActivity;
import com.hpp.accountantpro.ui.settings.UsersActivity;
import com.hpp.accountantpro.ui.vouchers.VoucherActivity;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.CrashLogger;
import com.hpp.accountantpro.utils.DemoDataSeeder;
import com.hpp.accountantpro.utils.GuidedTourHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

public class MainActivity extends BasicActivity {

    private ActivityMainBinding binding;
    private MainViewModel viewModel;
    private User currentUser;
    private PrefsManager prefsManager;

    private StatsCardAdapter statsCardAdapter;
    private ActivityAdapter activityAdapter;
    private boolean isPrivacyMode = false;
    private List<AppNotification> latestNotifications = new ArrayList<>();

    private double latestCashBalance = 0.0;
    private double latestPeriodProfit = 0.0;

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

        setupEdgeToEdge(binding.mainCoordinator, binding.floatingTopBarCard, binding.bottomNav);
        setupFloatingTopBar();
        setupCustomDrawer();
        setupBottomNavigation();
        setupDashboard();
        setupEnhancedDashboard();
        setupQuickActions();
        setupDemoBanner();

        CrashLogger.showPendingCrashIfAny(this);
        GuidedTourHelper.showIfNeeded(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null) {
            binding.bottomNav.setSelectedItemId(R.id.nav_home);
            binding.tvTopShopTitle.setText(getToolbarShopTitle());
            updateThemeToggleIcon();
            updateHeroCardDisplay();
        }
        if (viewModel != null) {
            viewModel.refreshCurrentFilter();
        }
    }

    private void setupFloatingTopBar() {
        binding.tvTopShopTitle.setText(getToolbarShopTitle());
        binding.tvTopModeSubtitle.setText(isAdvancedMode(this)
                ? R.string.mode_advanced_badge : R.string.mode_simple_badge);

        binding.btnMenu.setOnClickListener(v -> binding.drawerLayout.openDrawer(GravityCompat.START));

        updatePrivacyIcon();
        binding.btnPrivacyToggle.setOnClickListener(v -> {
            isPrivacyMode = !isPrivacyMode;
            prefsManager.saveBoolean(PrefsManager.KEY_PRIVACY_MODE, isPrivacyMode);
            updatePrivacyIcon();
            updateHeroCardDisplay();
            if (statsCardAdapter != null) statsCardAdapter.setPrivacyMode(isPrivacyMode);
            if (activityAdapter != null) activityAdapter.setPrivacyMode(isPrivacyMode);
            updateBarChartWithData(binding.content.chartSalesComparison, viewModel.getSalesChartData().getValue());
            updateLineChartWithData(binding.content.chartProfitTrend, viewModel.getProfitChartData().getValue());
            Toast.makeText(this, getString(isPrivacyMode ? R.string.privacy_mode_on : R.string.privacy_mode_off), Toast.LENGTH_SHORT).show();
        });

        updateThemeToggleIcon();
        binding.btnThemeToggle.setOnClickListener(v -> {
            boolean currentlyDark = isNightModeActive();
            setThemeMode(this, currentlyDark ? THEME_LIGHT : THEME_DARK);
        });

        viewModel.getNotifications().observe(this, list -> {
            latestNotifications = list != null ? list : new ArrayList<>();
            binding.viewNotifDot.setVisibility(latestNotifications.isEmpty() ? View.GONE : View.VISIBLE);
        });
        binding.btnNotifications.setOnClickListener(v -> showNotificationsDialog());

        setupScreenHelpButton(binding.floatingTopBarCard, getToolbarShopTitle());
    }

    private boolean isNightModeActive() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private void updateThemeToggleIcon() {
        binding.btnThemeToggle.setImageResource(isNightModeActive() ? R.drawable.ic_light_mode : R.drawable.ic_dark_mode);
    }

    private void updatePrivacyIcon() {
        binding.btnPrivacyToggle.setImageResource(isPrivacyMode ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
    }

    private void setupCustomDrawer() {
        List<NavMenuItem> menuItems = buildMenuBasedOnPermissions();
        ExpandableDrawerAdapter adapter = new ExpandableDrawerAdapter(this, menuItems, item -> {
            handleNavigation(item.actionId);
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });
        binding.rvDrawer.setLayoutManager(new LinearLayoutManager(this));
        binding.rvDrawer.setAdapter(adapter);

        binding.navHeader.tvHeaderName.setText(getToolbarShopTitle());
        if (currentUser != null) {
            String role = (currentUser.roleTitle != null && !currentUser.roleTitle.isEmpty())
                    ? " (" + currentUser.roleTitle + ")" : "";
            binding.navHeader.tvHeaderRole.setText((currentUser.fullName != null ? currentUser.fullName : currentUser.username) + role);
        }
        binding.navHeader.btnCloseDrawer.setOnClickListener(v -> binding.drawerLayout.closeDrawer(GravityCompat.START));

        boolean adv = isAdvancedMode(this);
        binding.navHeader.tvDrawerModeLabel.setText(adv ? R.string.mode_advanced_badge : R.string.mode_simple_badge);
        binding.navHeader.btnDrawerModeSwitch.setOnClickListener(v -> {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            setExperienceMode(this, adv ? MODE_SIMPLE : MODE_ADVANCED);
        });
    }

    private List<NavMenuItem> buildMenuBasedOnPermissions() {
        List<NavMenuItem> list = new ArrayList<>();

        NavMenuItem accounts = new NavMenuItem(getString(R.string.menu_accounts), R.drawable.ic_account_tree, R.color.icon_accounts, R.color.pastel_indigo_bg);
        accounts.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
        accounts.children.add(new NavMenuItem(getString(R.string.menu_customers_suppliers), "ACT_CUSTOMERS_LIST"));
        list.add(accounts);

        if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.menu_sales_multitab), R.drawable.ic_point_of_sale, R.color.icon_sales, R.color.pastel_emerald_bg, "ACT_POS"));
        }

        if (currentUser.canAccessPurchases || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.purchases), R.drawable.ic_shopping_cart, R.color.icon_purchases, R.color.pastel_amber_bg, "ACT_PURCHASE_NEW"));
        }

        if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
            NavMenuItem inventory = new NavMenuItem(getString(R.string.menu_items_warehouses), R.drawable.ic_inventory, R.color.icon_inventory, R.color.pastel_teal_bg);
            inventory.children.add(new NavMenuItem(getString(R.string.manage_items), "ACT_PRODUCT_LIST"));
            inventory.children.add(new NavMenuItem(getString(R.string.add_item), "ACT_ADD_PRODUCT"));
            list.add(inventory);
        }

        if (currentUser.canCreateReceipt || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
            NavMenuItem finance = new NavMenuItem(getString(R.string.menu_finance), R.drawable.ic_account_balance_wallet, R.color.icon_finance, R.color.pastel_rose_bg);
            finance.children.add(new NavMenuItem(getString(R.string.menu_receipt_payment_voucher), "ACT_VOUCHER"));
            finance.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
            list.add(finance);
        }

        if (currentUser.canViewReports || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.menu_financial_reports), R.drawable.ic_assessment, R.color.icon_reports, R.color.pastel_indigo_bg, "ACT_REPORTS"));
        }

        if (currentUser.canAccessSettings || currentUser.isSuperAdmin) {
            NavMenuItem settings = new NavMenuItem(getString(R.string.settings), R.drawable.ic_settings, R.color.icon_settings, R.color.pastel_slate_bg);
            settings.children.add(new NavMenuItem(getString(R.string.general_settings), "ACT_SETTINGS"));
            settings.children.add(new NavMenuItem(getString(R.string.menu_users), "ACT_USERS"));
            list.add(settings);
        }

        list.add(new NavMenuItem(getString(R.string.menu_onboarding_wizard), R.drawable.ic_play_arrow, R.color.icon_sales, R.color.pastel_emerald_bg, "ACT_ONBOARDING"));
        list.add(new NavMenuItem(getString(R.string.app_language), R.drawable.ic_language, R.color.icon_language, R.color.pastel_teal_bg, "ACT_LANGUAGE"));
        list.add(new NavMenuItem(getString(R.string.app_theme), R.drawable.ic_theme, R.color.icon_theme, R.color.pastel_amber_bg, "ACT_THEME"));
        list.add(new NavMenuItem(getString(R.string.menu_logout), R.drawable.ic_logout, R.color.icon_danger, R.color.pastel_rose_bg, "ACT_LOGOUT"));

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
            case "ACT_ONBOARDING":
                intent = new Intent(this, OnboardingActivity.class);
                break;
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
                return;
        }
        if (intent != null) startActivity(intent);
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
        AlertDialog dialog = builder.show();
        AppFontHelper.applyFontToDialog(this, dialog);
    }

    private void setupDashboard() {
        viewModel.getSalesChartData().observe(this, dataPoints ->
                updateBarChartWithData(binding.content.chartSalesComparison, dataPoints));
        viewModel.getProfitChartData().observe(this, dataPoints ->
                updateLineChartWithData(binding.content.chartProfitTrend, dataPoints));

        binding.content.btnPeriodToday.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodToday);
            viewModel.setFilterToday();
        });
        binding.content.btnPeriodWeek.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodWeek);
            viewModel.setFilterWeek();
        });
        binding.content.btnPeriodMonth.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodMonth);
            viewModel.setFilterMonth();
        });

        binding.content.btnSeeAll.setOnClickListener(v ->
                startActivity(new Intent(this, ReportsActivity.class)));
    }

    private void highlightHeroPeriod(TextView active) {
        TextView[] pills = {binding.content.btnPeriodToday, binding.content.btnPeriodWeek, binding.content.btnPeriodMonth};
        int darkEmerald = ContextCompat.getColor(this, R.color.primary_dark_color);
        int white = ContextCompat.getColor(this, android.R.color.white);
        for (TextView p : pills) {
            boolean sel = (p == active);
            p.setBackgroundResource(sel ? R.drawable.bg_pill_white : R.drawable.bg_pill_frosted);
            p.setTextColor(sel ? darkEmerald : white);
        }
    }

    private void updateHeroCardDisplay() {
        String sym = prefsManager.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
        if (sym.isEmpty()) sym = getString(R.string.local_currency_symbol);
        binding.content.tvHeroCurrencySymbol.setText(isPrivacyMode ? "" : sym);

        DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(Locale.US));
        binding.content.tvHeroCashBalance.setText(isPrivacyMode ? "••••••" : df.format(latestCashBalance));

        String profitFormatted = isPrivacyMode ? "••••" : UIHelper.formatCurrency(latestPeriodProfit, prefsManager);
        binding.content.tvHeroProfitBadge.setText(getString(R.string.hero_period_profit, profitFormatted));
    }

    private void setupEnhancedDashboard() {
        setupStatsCards();
        setupRecentActivities();
        setupChart();
        setupChartPeriodButtons();
    }

    private void setupStatsCards() {
        RecyclerView rvStatsCards = binding.content.rvStatsCards;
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
        viewModel.getProfitLossData().observe(this, v -> {
            latestPeriodProfit = v != null ? v.netProfit() : 0.0;
            updateHeroCardDisplay();
            updateStatsCardsData();
        });
        viewModel.getLowStockCount().observe(this, v -> updateStatsCardsData());
        viewModel.getInvoiceCount().observe(this, v -> updateStatsCardsData());
        viewModel.getCurrentCashBalance().observe(this, v -> {
            latestCashBalance = v != null ? v : 0.0;
            updateHeroCardDisplay();
            updateStatsCardsData();
        });
    }

    private void setupRecentActivities() {
        RecyclerView rvRecentActivities = binding.content.rvRecentActivities;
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
            binding.content.tvNoActivities.setVisibility(empty ? View.VISIBLE : View.GONE);
            rvRecentActivities.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
    }

    private void setupChart() {
        setupBarChart(binding.content.chartSalesComparison);
        setupLineChart(binding.content.chartProfitTrend);
    }

    private void setupBarChart(BarChart chart) {
        int textColor = ContextCompat.getColor(this, R.color.secondary_text_color);
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawBarShadow(false);
        chart.setDrawValueAboveBar(true);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);
        chart.setNoDataText(getString(R.string.no_chart_data));
        chart.setNoDataTextColor(textColor);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(ContextCompat.getColor(this, R.color.divider_color));
        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(textColor);

        chart.getAxisRight().setEnabled(false);
        chart.getLegend().setEnabled(true);
        chart.getLegend().setTextColor(textColor);
    }

    private void setupLineChart(LineChart chart) {
        int textColor = ContextCompat.getColor(this, R.color.secondary_text_color);
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);
        chart.setNoDataText(getString(R.string.no_chart_data));
        chart.setNoDataTextColor(textColor);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(ContextCompat.getColor(this, R.color.divider_color));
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
            entries.add(new BarEntry(i, (float) dataPoints.get(i).value));
            labels.add(dataPoints.get(i).label);
        }

        BarDataSet dataSet = new BarDataSet(entries, getString(R.string.sales));
        dataSet.setColor(ContextCompat.getColor(this, R.color.primary_color));
        dataSet.setValueTextColor(ContextCompat.getColor(this, R.color.primary_text_color));
        dataSet.setDrawValues(!isPrivacyMode);

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(0.55f);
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
            entries.add(new Entry(i, (float) dataPoints.get(i).value));
            labels.add(dataPoints.get(i).label);
        }

        LineDataSet dataSet = new LineDataSet(entries, getString(R.string.profit));
        int amberColor = ContextCompat.getColor(this, R.color.chartProfit);
        dataSet.setColor(amberColor);
        dataSet.setCircleColor(amberColor);
        dataSet.setLineWidth(2.4f);
        dataSet.setCircleRadius(4f);
        dataSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        dataSet.setValueTextSize(10f);
        dataSet.setValueTextColor(ContextCompat.getColor(this, R.color.primary_text_color));
        dataSet.setDrawValues(!isPrivacyMode);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(amberColor);
        dataSet.setFillAlpha(35);

        LineData lineData = new LineData(dataSet);
        chart.getAxisLeft().setDrawLabels(!isPrivacyMode);
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.setData(lineData);
        chart.invalidate();
    }

    private void setupChartPeriodButtons() {
        binding.content.btnChartDaily.setOnClickListener(v -> {
            highlightChartPeriod(binding.content.btnChartDaily);
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_DAILY);
        });
        binding.content.btnChartWeekly.setOnClickListener(v -> {
            highlightChartPeriod(binding.content.btnChartWeekly);
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_WEEKLY);
        });
        binding.content.btnChartMonthly.setOnClickListener(v -> {
            highlightChartPeriod(binding.content.btnChartMonthly);
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_MONTHLY);
        });
    }

    private void highlightChartPeriod(TextView active) {
        TextView[] pills = {binding.content.btnChartDaily, binding.content.btnChartWeekly, binding.content.btnChartMonthly};
        int white = ContextCompat.getColor(this, android.R.color.white);
        int muted = ContextCompat.getColor(this, R.color.secondary_text_color);
        for (TextView p : pills) {
            boolean sel = (p == active);
            p.setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : android.R.color.transparent);
            p.setTextColor(sel ? white : muted);
        }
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
        binding.content.cardQuickSale.setOnClickListener(v -> {
            if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, SalesActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.content.cardQuickPurchase.setOnClickListener(v -> {
            if (currentUser.canAccessPurchases || currentUser.canAddPurchaseInvoice || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, PurchasesActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_purchases_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.content.cardQuickVoucher.setOnClickListener(v -> {
            if (currentUser.canCreateReceipt || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, VoucherActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.content.cardQuickExpense.setOnClickListener(v -> {
            if (currentUser.canAddExpense || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, VoucherActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.fabAdd.setOnClickListener(v -> {
            if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, AddProductActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupBottomNavigation() {
        binding.bottomNav.setSelectedItemId(R.id.nav_home);
        AppFontHelper.applyFontToMenu(this, binding.bottomNav.getMenu());
        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                binding.mainScrollView.smoothScrollTo(0, 0);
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
        boolean isDemo = prefsManager.getBoolean(PrefsManager.KEY_IS_DEMO_MODE, false);
        binding.content.cardDemoBanner.setVisibility(isDemo ? View.VISIBLE : View.GONE);
        binding.content.btnClearDemoData.setOnClickListener(v -> {
            AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.confirm_clear_demo_title)
                    .setMessage(R.string.confirm_clear_demo_msg)
                    .setPositiveButton(R.string.btn_clear_demo_data, (d, w) ->
                            Executors.newSingleThreadExecutor().execute(() -> {
                                DemoDataSeeder.clearDemoDataSync(this);
                                runOnUiThread(() -> {
                                    binding.content.cardDemoBanner.setVisibility(View.GONE);
                                    Toast.makeText(this, getString(R.string.msg_demo_cleared), Toast.LENGTH_LONG).show();
                                    if (viewModel != null) viewModel.refreshCurrentFilter();
                                });
                            }))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            AppFontHelper.applyFontToDialog(this, dialog);
        });
    }
}
