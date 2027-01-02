package com.hpp.accountantpro.ui.main;
import com.hpp.accountantpro.ui.inventory.StockOperationsActivity;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.LocalSessionReset;
import com.hpp.accountantpro.utils.NotificationHelper;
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
import com.hpp.accountantpro.ui.onboarding.OnboardingBottomSheet;
import com.hpp.accountantpro.ui.partners.PartnersListActivity;
import com.hpp.accountantpro.ui.purchases.PurchasesActivity;
import com.hpp.accountantpro.ui.reports.ReportsActivity;
import com.hpp.accountantpro.utils.StaffReports;
import com.hpp.accountantpro.ui.sales.SalesActivity;
import com.hpp.accountantpro.ui.settings.SettingsActivity;
import com.hpp.accountantpro.ui.settings.UsersActivity;
import com.hpp.accountantpro.ui.vouchers.QuickExpenseBottomSheet;
import com.hpp.accountantpro.ui.vouchers.QuickVoucherBottomSheet;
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
    private final com.hpp.accountantpro.data.cloud.DeviceSessionWatcher deviceSessionWatcher = new com.hpp.accountantpro.data.cloud.DeviceSessionWatcher();
    // P2-5: أُزيلت النسخة المكررة — AppSyncLifecycleManager هو المرجع
    private final Runnable cloudSyncRefreshListener = this::refreshDashboardFromCloudSync;

    public static final String EXTRA_SHOW_ONBOARDING = "extra_show_onboarding";
    private static final String TAG_ONBOARDING_SHEET = "sheet_onboarding";

    private ActivityMainBinding binding;
    private MainViewModel viewModel;
    private User currentUser;
    private PrefsManager prefsManager;

    private StatsCardAdapter statsCardAdapter;
    private HomeCards homeCards;
    private ActivityAdapter activityAdapter;
    private boolean isPrivacyMode = false;
    private com.google.firebase.firestore.ListenerRegistration bell;

    private double latestCashBalance = 0.0;
    private double latestPeriodProfit = 0.0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SessionManager session = SessionManager.getInstance(this);
        if (LocalSessionReset.pending(this) || !session.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        currentUser = session.getCurrentUser();
        prefsManager = PrefsManager.getInstance(this);
        if (prefsManager.getBoolean(PrefsManager.KEY_PENDING_CURRENCY_SETUP, false)) {
            Intent loginIntent = new Intent(this, LoginActivity.class);
            loginIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(loginIntent);
            finish();
            return;
        }
        isPrivacyMode = prefsManager.getBoolean(PrefsManager.KEY_PRIVACY_MODE, false);

        CrashLogger.showPendingCrashIfAny(this);
        viewModel = new ViewModelProvider(this).get(MainViewModel.class);

        setupEdgeToEdgeFloating(
                binding.mainCoordinator,
                binding.floatingTopBarCard,
                binding.floatingDockCard,
                binding.floatingDrawerCard
        );
        setupFloatingTopBar();
        setupCustomDrawer();
        if (com.hpp.accountantpro.sync.ShiftSync.supervisor(currentUser))
            com.hpp.accountantpro.data.AppDatabase.getDatabase(this).userDao().hasStaff(
                    currentUser.isSuperAdmin ? currentUser.id : "").observe(this, present -> {
                hasStaff = Boolean.TRUE.equals(present);
                setupCustomDrawer();
            });
        setupFloatingBottomDock();
        setupQuickActions();
        if (isStaffHome()) setupStaffHome();
        else {
            setupEnhancedDashboard();
            setupDashboard();
        }
        setupDemoBanner();


        boolean needsOnboarding = needsCompanySetup();
        if (needsOnboarding && savedInstanceState == null) {
            showOnboardingSheet(false);
        } else {
            GuidedTourHelper.showIfNeeded(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if(viewModel!=null)viewModel.refreshExpiry();
        refreshDeletion();
        if (binding != null) {
            highlightFloatingDockHome();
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
            if (homeCards!=null) homeCards.visibility(isPrivacyMode);
            prefsManager.saveBoolean(PrefsManager.KEY_PRIVACY_MODE, isPrivacyMode);
            updatePrivacyIcon();
            updateHeroCardDisplay();
            if (statsCardAdapter != null) statsCardAdapter.setPrivacyMode(isPrivacyMode);
            if (activityAdapter != null) activityAdapter.setPrivacyMode(isPrivacyMode);
            MainViewModel.ChartBundle b = viewModel.getChartBundle().getValue();
            if (b != null) {
                updateGroupedChart(binding.content.chartSalesComparison, b.salesPoints, b.profitPoints);
            }
            Toast.makeText(this, getString(isPrivacyMode ? R.string.privacy_mode_on : R.string.privacy_mode_off), Toast.LENGTH_SHORT).show();
        });

        updateThemeToggleIcon();
        // Phase 5: ضغط مطول على زر الثيم يفتح شاشة التشخيص
        binding.btnThemeToggle.setOnLongClickListener(v -> {
            if (!com.hpp.accountantpro.ui.common.DiagnosticBottomSheet.isDebuggable(this)) return true;
            com.hpp.accountantpro.ui.common.DiagnosticBottomSheet.newInstance()
                    .show(getSupportFragmentManager(), "diagnostic_sheet");
            return true;
        });
        binding.btnThemeToggle.setOnClickListener(v -> {
            boolean currentlyDark = isNightModeActive();
            setThemeMode(this, currentlyDark ? THEME_LIGHT : THEME_DARK);
        });

        binding.btnNotifications.setOnClickListener(v ->
                NotificationsBottomSheet.newInstance().show(getSupportFragmentManager(), "sheet_notifications"));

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

    private boolean hasStaff, checkingShift;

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
        
        // زر تسجيل الدخول للضيوف فقط (أعلى القائمة)
        boolean isGuest = "GUEST".equalsIgnoreCase(prefsManager.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST"));
        if (isGuest) {
            NavMenuItem guestLogin = new NavMenuItem(
                    getString(R.string.guest_login_to_upgrade),
                    R.drawable.ic_account_circle,
                    R.color.primary_color,
                    R.color.pastel_emerald_bg,
                    "ACT_GUEST_LOGIN"
            );
            list.add(guestLogin);
        }


        NavMenuItem accounts = new NavMenuItem(getString(R.string.menu_accounts), R.drawable.ic_account_tree, R.color.icon_accounts, R.color.pastel_indigo_bg);
        if (com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(currentUser)) {
            accounts.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
        }
        accounts.children.add(new NavMenuItem(getString(R.string.menu_customers_suppliers), "ACT_CUSTOMERS_LIST"));
        if (currentUser.isSuperAdmin || currentUser.canManageUsers || com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(currentUser)) {
            accounts.children.add(new NavMenuItem(getString(R.string.menu_employees), "ACT_EMPLOYEES"));
        }
        accounts.children.add(new NavMenuItem(getString(R.string.menu_debt_collection), "ACT_DEBT_COLLECTION"));
        list.add(accounts);

        if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.menu_sales_multitab), R.drawable.ic_point_of_sale, R.color.icon_sales, R.color.pastel_emerald_bg, "ACT_POS"));
            if(!currentUser.canAccessInventory&&!currentUser.isSuperAdmin)list.add(new NavMenuItem(getString(R.string.hold205),R.drawable.ic_inventory,R.color.icon_inventory,R.color.pastel_teal_bg,"ACT_HOLD205"));
        }

        if (currentUser.canAccessPurchases || currentUser.canAddPurchaseInvoice || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.purchases), R.drawable.ic_shopping_cart, R.color.icon_purchases, R.color.pastel_amber_bg, "ACT_PURCHASE_NEW"));
        }

        if (currentUser.canDoReturn || currentUser.canDoPurchaseReturn || currentUser.isSuperAdmin) {
            list.add(new NavMenuItem(getString(R.string.menu_returns), R.drawable.ic_assignment_return, R.color.icon_purchases, R.color.pastel_amber_bg, "ACT_RETURNS"));
        }
        if(com.hpp.accountantpro.ui.sales.QuoteSheet.allowed(this))
            list.add(new NavMenuItem(getString(R.string.invoice_type_quotation),R.drawable.ic_receipt,
                    R.color.icon_sales,R.color.pastel_emerald_bg,"ACT_QUOTE"));

        if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
            NavMenuItem inventory = new NavMenuItem(getString(R.string.menu_items_warehouses), R.drawable.ic_inventory, R.color.icon_inventory, R.color.pastel_teal_bg);
            inventory.children.add(new NavMenuItem(getString(R.string.manage_items), "ACT_PRODUCT_LIST"));
            inventory.children.add(new NavMenuItem(getString(R.string.add_item), "ACT_ADD_PRODUCT"));
            inventory.children.add(new NavMenuItem(getString(R.string.menu_barcode_studio), "ACT_BARCODE_STUDIO"));
            if (currentUser.canEditStock || currentUser.isSuperAdmin) {
                inventory.children.add(new NavMenuItem(getString(R.string.menu_stock_audit), "ACT_STOCK_AUDIT"));
            }
            if(currentUser.canOpenPOS||currentUser.isSuperAdmin)inventory.children.add(new NavMenuItem(getString(R.string.hold205),"ACT_HOLD205"));
            inventory.children.add(new NavMenuItem(getString(R.string.serial205),"ACT_SERIAL205"));
            inventory.children.add(new NavMenuItem(getString(R.string.branch205),"ACT_BRANCH205"));
            if (StockOperationsActivity.allowed(currentUser,false))
                inventory.children.add(new NavMenuItem(getString(R.string.tr_title),"ACT_TRANSFER_STOCK"));
            if (StockOperationsActivity.allowed(currentUser,true))
                inventory.children.add(new NavMenuItem(getString(R.string.exp_title),"ACT_EXPIRED_STOCK"));
            list.add(inventory);
        }

        if (currentUser.canCreateReceipt || currentUser.canCreatePayment || currentUser.canAddExpense || currentUser.canTransferBoxes || currentUser.canCloseShift || currentUser.canManageAccounts || currentUser.canAccessSettings || currentUser.isSuperAdmin) {
            NavMenuItem finance = new NavMenuItem(getString(R.string.menu_finance), R.drawable.ic_account_balance_wallet, R.color.icon_finance, R.color.pastel_rose_bg);
            if (currentUser.canCreateReceipt || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
                finance.children.add(new NavMenuItem(getString(R.string.menu_receipt_payment_voucher), "ACT_VOUCHER"));
            }
            if (currentUser.canAddExpense || currentUser.canCreatePayment || currentUser.isSuperAdmin) {
                finance.children.add(new NavMenuItem(getString(R.string.menu_quick_expense), "ACT_QUICK_EXPENSE"));
            }
            if (currentUser.canTransferBoxes || currentUser.isSuperAdmin) {
                finance.children.add(new NavMenuItem(getString(R.string.menu_cash_transfer), "ACT_CASH_TRANSFER"));
            }
            if (currentUser.canCloseShift || currentUser.isSuperAdmin) {
                finance.children.add(new NavMenuItem(getString(R.string.menu_shift_closing), "ACT_SHIFT_CLOSING"));
            }
            if (currentUser.isSuperAdmin || currentUser.canTransferBoxes || currentUser.canManageAccounts || currentUser.canAccessSettings) {
                finance.children.add(new NavMenuItem(getString(R.string.boxes_banks_title), "ACT_BOXES_BANKS"));
            }
            if (!isStaffHome()) finance.children.add(new NavMenuItem(getString(R.string.menu_currencies_rates), "ACT_CURRENCIES"));
            if (com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(currentUser)) {
                finance.children.add(new NavMenuItem(getString(R.string.accounts_chart), "ACT_ACCOUNTS"));
            }
            list.add(finance);
        }

        if (StaffReports.allowed(currentUser)) {
            list.add(new NavMenuItem(getString(R.string.menu_financial_reports), R.drawable.ic_assessment, R.color.icon_reports, R.color.pastel_indigo_bg, "ACT_REPORTS"));
        }
        if (hasStaff && com.hpp.accountantpro.sync.ShiftSync.supervisor(currentUser)) {
            list.add(new NavMenuItem(getString(R.string.guide_shifts), R.drawable.ic_assessment,
                    R.color.icon_reports, R.color.pastel_indigo_bg, "ACT_HANDOVERS"));
        }

        if (currentUser.canAccessSettings || currentUser.canManageUsers || currentUser.isSuperAdmin) {
            NavMenuItem settings = new NavMenuItem(getString(R.string.settings), R.drawable.ic_settings, R.color.icon_settings, R.color.pastel_slate_bg);
            if(currentUser.canAccessSettings || currentUser.isSuperAdmin) settings.children.add(new NavMenuItem(getString(R.string.general_settings), "ACT_SETTINGS"));
            if(currentUser.canManageUsers || currentUser.isSuperAdmin) settings.children.add(new NavMenuItem(getString(R.string.menu_users), "ACT_USERS"));
            list.add(settings);
        }

        if (needsCompanySetup()) list.add(new NavMenuItem(getString(R.string.menu_onboarding_wizard), R.drawable.ic_rocket_launch, R.color.icon_sales, R.color.pastel_emerald_bg, "ACT_ONBOARDING"));
        list.add(new NavMenuItem(getString(R.string.app_language), R.drawable.ic_language, R.color.icon_language, R.color.pastel_teal_bg, "ACT_LANGUAGE"));
        list.add(new NavMenuItem(getString(R.string.app_theme), R.drawable.ic_theme, R.color.icon_theme, R.color.pastel_amber_bg, "ACT_THEME"));
        list.add(new NavMenuItem(getString(R.string.menu_manual), R.drawable.ic_menu_book, R.color.icon_reports, R.color.pastel_indigo_bg, "ACT_MANUAL"));
        list.add(new NavMenuItem(getString(R.string.menu_logout), R.drawable.ic_logout, R.color.icon_danger, R.color.pastel_rose_bg, "ACT_LOGOUT"));

        return list;
    }

    private void handleNavigation(String actionId) {
        Intent intent = null;
        switch (actionId) {
            case "ACT_GUEST_LOGIN":
                Intent loginIntent = new Intent(this, LoginActivity.class);
                loginIntent.putExtra(LoginActivity.EXTRA_UPGRADE_FROM_GUEST, true);
                loginIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(loginIntent);
                finish();
                return;
            case "ACT_HANDOVERS":
                new com.hpp.accountantpro.ui.reports.HandoverSheet().show(getSupportFragmentManager(), "handover");
                return;
            case "ACT_QUOTE":
                intent=new Intent(this,SalesActivity.class).putExtra(SalesActivity.EXTRA_QUOTE,true);
                break;
            case "ACT_POS":
            case "ACT_SALES_LIST":
                intent = new Intent(this, SalesActivity.class);
                break;
            case "ACT_PURCHASE_NEW":
            case "ACT_PURCHASE_LIST":
                intent = new Intent(this, PurchasesActivity.class);
                break;
            case "ACT_RETURNS":
                openInvoiceReturnSheet(null);
                return;
            case "ACT_VOUCHER":
                openQuickVoucherSheet(null);
                return;
            case "ACT_QUICK_EXPENSE":
                openQuickExpenseSheet();
                return;
            case "ACT_CASH_TRANSFER":
                openCashTransferSheet();
                return;
            case "ACT_SHIFT_CLOSING":
                openShiftClosingSheet();
                return;
            case "ACT_BOXES_BANKS":
                if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canTransferBoxes
                        && !currentUser.canManageAccounts && !currentUser.canAccessSettings) {
                    Toast.makeText(this, R.string.err_no_transfer_permission, Toast.LENGTH_SHORT).show();
                    return;
                }
                com.hpp.accountantpro.ui.vouchers.BoxesBanksBottomSheet.newInstance()
                        .show(getSupportFragmentManager(), "sheet_boxes_banks");
                return;
            case "ACT_CURRENCIES":
                com.hpp.accountantpro.ui.settings.CurrencyManagerBottomSheet.newInstance()
                        .show(getSupportFragmentManager(), "sheet_currency_manager");
                return;
            case "ACT_CUSTOMERS_LIST":
                intent = new Intent(this, PartnersListActivity.class);
                break;
            case "ACT_DEBT_COLLECTION":
                openDebtCollectionSheet();
                return;
            case "ACT_ACCOUNTS":
                if (!com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(currentUser)) {
                    Toast.makeText(this, R.string.err_no_chart_of_accounts_permission, Toast.LENGTH_LONG).show();
                    return;
                }
                intent = new Intent(this, AccountsActivity.class);
                break;
            case "ACT_ADD_PRODUCT":
                intent = new Intent(this, AddProductActivity.class);
                break;
            case "ACT_PRODUCT_LIST":
                intent = new Intent(this, ProductListActivity.class);
                break;
            case "ACT_BARCODE_STUDIO":
                intent = new Intent(this, com.hpp.accountantpro.ui.inventory.BarcodePrintActivity.class);
                break;
            case "ACT_HOLD205": new com.hpp.accountantpro.ui.inventory.BranchDesk(this).drafts();return;
            case "ACT_SERIAL205": new com.hpp.accountantpro.ui.inventory.BranchDesk(this).serials(); return;
            case "ACT_BRANCH205": new com.hpp.accountantpro.ui.inventory.BranchDesk(this).branches(); return;
            case "ACT_TRANSFER_STOCK":
                intent = new Intent(this, StockOperationsActivity.class);
                break;
            case "ACT_EXPIRED_STOCK":
                intent = new Intent(this, StockOperationsActivity.class).putExtra("disposal",true);
                break;
            case "ACT_STOCK_AUDIT":
                openStockAuditSheet(false);
                return;
            case "ACT_REPORTS":
                intent = new Intent(this, ReportsActivity.class);
                break;
            case "ACT_SETTINGS":
                intent = new Intent(this, SettingsActivity.class);
                break;
            case "ACT_USERS":
                intent = new Intent(this, UsersActivity.class);
                break;
            case "ACT_EMPLOYEES":
                intent = new Intent(this, com.hpp.accountantpro.ui.employees.EmployeesActivity.class);
                break;
            case "ACT_ONBOARDING":
                showOnboardingSheet(true);
                return;
            case "ACT_LANGUAGE":
                showLanguagePickerDialog();
                return;
            case "ACT_THEME":
                showThemePickerDialog();
                return;
            case "ACT_MANUAL":
                com.hpp.accountantpro.ui.common.ScreenHelpBottomSheet.openManual(this);
                return;
            case "ACT_LOGOUT":
                LocalSessionReset.confirm(this,deviceSessionWatcher::stop);
                return;
            default:
                return;
        }
        if (intent != null) startActivity(intent);
    }

    private boolean needsCompanySetup() {
        return currentUser!=null && currentUser.isSuperAdmin
                && !"EMPLOYEE".equals(prefsManager.getString(PrefsManager.KEY_AUTH_TYPE,"GUEST"))
                && !prefsManager.getBoolean(PrefsManager.KEY_ONBOARDING_DONE,false);
    }

    private void showOnboardingSheet(boolean cancelable) {
        if (!needsCompanySetup()) return;
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        if (getSupportFragmentManager().findFragmentByTag(TAG_ONBOARDING_SHEET) != null) return;
        OnboardingBottomSheet sheet = OnboardingBottomSheet.newInstance(cancelable);
        sheet.setOnOnboardingFinishedListener((demoSeeded, modeChanged) -> {
            if (isFinishing() || isDestroyed()) return;
            setupCustomDrawer();
            if (modeChanged) {
                recreate();
                return;
            }
            binding.tvTopShopTitle.setText(getToolbarShopTitle());
            binding.navHeader.tvHeaderName.setText(getToolbarShopTitle());
            binding.tvTopModeSubtitle.setText(isAdvancedMode(this)
                    ? R.string.mode_advanced_badge : R.string.mode_simple_badge);
            updateHeroCardDisplay();
            setupDemoBanner();
            if (viewModel != null) {
                viewModel.refreshCurrentFilter();
            }
            GuidedTourHelper.showIfNeeded(this);
        });
        sheet.show(getSupportFragmentManager(), TAG_ONBOARDING_SHEET);
    }

    private boolean isStaffHome() {
        return StaffReports.category(currentUser) != 0;
    }

    private void setupStaffHome() {
        var c = binding.content;
        int category = StaffReports.category(currentUser);
        if (StaffReports.allowed(currentUser)) {
            c.heroCaption.setText(category == 3 ? R.string.personal_stock : category == 2 ? R.string.personal_net_purchases : R.string.personal_net_sales);
            c.chartCaption.setText(category == 3 ? R.string.personal_stock_chart : category == 2 ? R.string.personal_purchases_chart : R.string.personal_sales_chart);
            c.chartFirst.setText(category == 3 ? R.string.personal_incoming : category == 2 ? R.string.personal_purchases : R.string.personal_sales);
            c.chartSecond.setText(category == 3 ? R.string.personal_outgoing : R.string.personal_returns);
            if (currentUser.requireShiftOpening) {
                com.hpp.accountantpro.data.AppDatabase.getDatabase(this).shiftDao()
                        .observeOpenId(currentUser.id).observe(this, id -> {
                            latestCashBalance = 0;
                            updateHeroCardDisplay();
                            c.chartSalesComparison.clear();
                            viewModel.refreshCurrentFilter();
                        });
            }
            setupGroupedBarChart(c.chartSalesComparison);
            setupDashboard();
            c.ownerHero.setOnClickListener(v -> startActivity(new Intent(this, ReportsActivity.class)));
        } else {
            c.ownerHero.setVisibility(View.GONE);
            c.ownerChart.setVisibility(View.GONE);
        }
        boolean recent = (category == 3 || "CASHIER".equals(currentUser.roleCode)) && StaffReports.allowed(currentUser);
        c.ownerRecent.setVisibility(recent ? View.VISIBLE : View.GONE);
        c.rvStatsCards.setVisibility(View.GONE);
        c.rvRecentActivities.setVisibility(View.GONE);
        if (recent) setupRecentActivities();
        if (!currentUser.canOpenPOS) c.cardQuickSale.setVisibility(View.GONE);
        if (!currentUser.canAccessPurchases) c.cardQuickPurchase.setVisibility(View.GONE);
        if (!currentUser.canAddExpense) c.cardQuickExpense.setVisibility(View.GONE);
        if (!currentUser.canCreateReceipt && !currentUser.canCreatePayment)
            c.cardQuickVoucher.setVisibility(View.GONE);
        c.staffPanel.setVisibility(View.VISIBLE);
        var summary = getLayoutInflater().inflate(R.layout.item_report_card, c.staffPanel, false);
        c.staffPanel.addView(summary);
        ((TextView)summary.findViewById(R.id.tvReportTitle)).setText(currentUser.fullName);
        ((TextView)summary.findViewById(R.id.tvReportDescription)).setText(currentUser.roleTitle);
        summary.findViewById(R.id.layoutRecordCount).setVisibility(View.GONE);
        summary.findViewById(R.id.tvLastUpdated).setVisibility(View.GONE);
        if (currentUser.canCloseShift && !"CASHIER".equals(currentUser.roleCode)) {
            var close = new com.google.android.material.button.MaterialButton(this);
            close.setText(R.string.menu_shift_closing);
            close.setOnClickListener(v -> openShiftClosingSheet());
            c.staffPanel.addView(close);
        }
        if (StaffReports.allowed(currentUser)) {
            summary.setOnClickListener(v -> startActivity(new Intent(this, ReportsActivity.class)));
        }
    }

    private void setupDashboard() {
        viewModel.getChartBundle().observe(this, bundle -> {
            if (bundle != null) {
                if (isStaffHome()) {
                    double first = 0, second = 0;
                    for (var point : bundle.salesPoints) first += point.value;
                    for (var point : bundle.profitPoints) second += point.value;
                    latestCashBalance = StaffReports.category(currentUser) == 3 ? first + second : first - second;
                    updateHeroCardDisplay();
                }
                updateGroupedChart(binding.content.chartSalesComparison, bundle.salesPoints, bundle.profitPoints);
            }
        });

        binding.content.btnPeriodToday.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodToday);
            viewModel.setFilterToday();
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_DAILY);
        });
        binding.content.btnPeriodWeek.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodWeek);
            viewModel.setFilterWeek();
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_WEEKLY);
        });
        binding.content.btnPeriodMonth.setOnClickListener(v -> {
            highlightHeroPeriod(binding.content.btnPeriodMonth);
            viewModel.setFilterMonth();
            viewModel.setChartPeriod(MainViewModel.CHART_PERIOD_MONTHLY);
        });

        binding.content.btnSeeAll.setOnClickListener(v ->
                startActivity(new Intent(this, AllMovementsActivity.class)));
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
        sym = com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(
                prefsManager.getString(PrefsManager.KEY_CURRENCY_CODE, ""), sym);
        binding.content.tvHeroCurrencySymbol.setText(isPrivacyMode ? "" : sym);

        binding.content.tvHeroCashBalance.setText(isPrivacyMode ? "••••••" : UIHelper.formatSmartAmount(latestCashBalance));

        if (isStaffHome()) {
            binding.content.tvHeroProfitBadge.setText(currentUser.roleTitle);
            if (StaffReports.category(currentUser) == 3) binding.content.tvHeroCurrencySymbol.setText("");
            return;
        }
        String profitFormatted = isPrivacyMode ? "••••" : UIHelper.formatCurrency(latestPeriodProfit, prefsManager);
        binding.content.tvHeroProfitBadge.setText(getString(R.string.hero_period_profit, profitFormatted));
    }

    private void setupEnhancedDashboard() {
        if (!isAdvancedMode(this)) binding.content.heroCaption.setText(R.string.easy_cash);
        setupStatsCards();
        setupRecentActivities();
        setupGroupedBarChart(binding.content.chartSalesComparison);
    }

    private void setupStatsCards() {
        RecyclerView rvStatsCards = binding.content.rvStatsCards;
        statsCardAdapter = new StatsCardAdapter();
        statsCardAdapter.setPrefsManager(prefsManager);
        statsCardAdapter.setPrivacyMode(isPrivacyMode);
        statsCardAdapter.setOnStatsClickListener(card -> {
            if (card == null || card.id == null) return;
            if (homeCards!=null && ("top".equals(card.id) || "staff".equals(card.id))) {
                homeCards.rankings("top".equals(card.id));
                return;
            }
            openFinancialReport(card.id);
        });

        rvStatsCards.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvStatsCards.setAdapter(statsCardAdapter);
        if (currentUser!=null && (currentUser.isSuperAdmin || ("ACCOUNTANT".equals(currentUser.roleCode) && currentUser.canViewReports && currentUser.canViewCostPrice && currentUser.canViewCapital))) {
            var c=binding.content;
            homeCards=new HomeCards(this,statsCardAdapter,currentUser,c.briefBody,c.briefToggle);
            c.briefPanel.setVisibility(View.VISIBLE);
            homeCards.visibility(isPrivacyMode);
            if(com.hpp.accountantpro.ui.reports.CatalogSearch.allowed(currentUser)){
                c.catalogSearch.setVisibility(View.VISIBLE);
                c.catalogSearch.setOnClickListener(v->{
                    if(!isPrivacyMode)com.hpp.accountantpro.ui.reports.OperationalDetailActivity.launch(this,"SEARCH",0,0);
                });
            }
            c.customCards.setOnClickListener(v->homeCards.edit());
        }

        viewModel.getStatsCardsData().observe(this, cards -> {
            if (cards != null && !cards.isEmpty()) {
                if (homeCards==null) statsCardAdapter.setCards(cards);
                else homeCards.refresh(cards,viewModel.getActiveDateRange(),viewModel.getLowStockCount().getValue()==null?0:viewModel.getLowStockCount().getValue());
            }
        });

        viewModel.getTotalSales().observe(this, v -> updateStatsCardsData());
        viewModel.getProfitLossData().observe(this, v -> {
            latestPeriodProfit = v != null ? v.netProfit() : 0.0;
            updateHeroCardDisplay();
            updateStatsCardsData();
        });
        viewModel.expiryNotice.observe(this,this::showExpiryBadge);
        viewModel.getLowStockCount().observe(this, v -> updateStatsCardsData());
        viewModel.getInvoiceCount().observe(this, v -> updateStatsCardsData());
        viewModel.getCurrentCashBalance().observe(this, v -> {
            latestCashBalance = v != null ? v : 0.0;
            updateHeroCardDisplay();
            updateStatsCardsData();
        });
    }

    static ActivityAdapter movementAdapter(android.app.Activity host, com.hpp.accountantpro.data.entities.User currentUser) {
        return new ActivityAdapter(activityItem -> {
            if (activityItem == null || activityItem.id == null || activityItem.id.trim().isEmpty()) {
                return;
            }
            if (activityItem.type == MainViewModel.ActivityItem.TYPE_INVOICE
                    || activityItem.type == MainViewModel.ActivityItem.TYPE_PURCHASE) {
                com.hpp.accountantpro.utils.DocumentPreviewHelper.showInvoicePreview(
                        host, activityItem.id, currentUser);
            } else if (activityItem.type == MainViewModel.ActivityItem.TYPE_RECEIPT
                    || activityItem.type == MainViewModel.ActivityItem.TYPE_PAYMENT) {
                com.hpp.accountantpro.utils.DocumentPreviewHelper.showVoucherPreview(
                        host, activityItem.id, currentUser);
            }
        });
    }

    private void setupRecentActivities() {
        RecyclerView rvRecentActivities = binding.content.rvRecentActivities;
        activityAdapter = movementAdapter(this, currentUser);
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

    private void setupGroupedBarChart(BarChart chart) {
        int textColor = ContextCompat.getColor(this, R.color.secondary_text_color);
        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setDrawBarShadow(false);
        chart.setDrawValueAboveBar(false);
        chart.setPinchZoom(false);
        chart.setScaleEnabled(false);
        chart.setExtraBottomOffset(4f);
        chart.setNoDataText(getString(R.string.no_chart_data));
        chart.setNoDataTextColor(textColor);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setCenterAxisLabels(true);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(textColor);
        xAxis.setTextSize(10f);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(ContextCompat.getColor(this, R.color.divider_color));
        leftAxis.setDrawAxisLine(false);
        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(textColor);
        leftAxis.setTextSize(10f);

        chart.getAxisRight().setEnabled(false);
        chart.getLegend().setEnabled(false);
    }

    private void updateGroupedChart(BarChart chart,
                                    List<MainViewModel.ChartDataPoint> salesPoints,
                                    List<MainViewModel.ChartDataPoint> profitPoints) {
        if (chart == null) return;
        if (salesPoints == null || salesPoints.isEmpty()) {
            chart.clear();
            chart.invalidate();
            return;
        }

        int count = salesPoints.size();
        List<BarEntry> salesEntries = new ArrayList<>();
        List<BarEntry> profitEntries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            float sVal = (float) Math.max(0.0, salesPoints.get(i).value);
            float pVal = (profitPoints != null && i < profitPoints.size())
                    ? (float) Math.max(0.0, profitPoints.get(i).value)
                    : 0f;
            salesEntries.add(new BarEntry(i, sVal));
            profitEntries.add(new BarEntry(i, pVal));
            labels.add(salesPoints.get(i).label);
        }

        BarDataSet salesSet = new BarDataSet(salesEntries, binding.content.chartFirst.getText().toString());
        salesSet.setColor(ContextCompat.getColor(this, R.color.primary_color));
        salesSet.setDrawValues(false);

        BarDataSet profitSet = new BarDataSet(profitEntries, binding.content.chartSecond.getText().toString());
        profitSet.setColor(ContextCompat.getColor(this, R.color.chartProfit));
        profitSet.setDrawValues(false);

        float groupSpace = 0.28f;
        float barSpace = 0.06f;
        float barWidth = 0.30f;

        BarData data = new BarData(salesSet, profitSet);
        data.setBarWidth(barWidth);

        chart.getAxisLeft().setDrawLabels(!isPrivacyMode);
        XAxis xAxis = chart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setAxisMinimum(0f);
        xAxis.setAxisMaximum(count);

        chart.setData(data);
        chart.groupBars(0f, groupSpace, barSpace);
        chart.animateY(320);
        chart.invalidate();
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

        binding.content.cardQuickVoucher.setOnClickListener(v -> openQuickVoucherSheet(null));

        binding.content.cardQuickExpense.setOnClickListener(v -> openQuickExpenseSheet());
    }

    private void openFinancialReport(String cardId) {
        if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canViewReports) {
            Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType type;
        switch (cardId == null ? "" : cardId) {
            case "expenses": type=com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.EXPENSES_SUMMARY; break;
            case "stockValue": type=com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.INVENTORY_VALUATION; break;
            case "purchases": type=com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.PURCHASE_ITEM; break;
            case "receivable": case "payable": type=com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.BALANCE_SHEET; break;
            case "sales":   type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.SALES_SUMMARY; break;
            case "orders":  type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.SALES_SUMMARY; break;
            case "profit":  type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.INCOME_STATEMENT; break;
            case "cash":    type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.CASHFLOW_IN_OUT; break;
            case "inventory": type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.STOCK_LOW; break;
            default:        type = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType.INCOME_STATEMENT; break;
        }
        Long[] range = viewModel != null ? viewModel.getActiveDateRange() : null;
        long from = (range != null && range.length == 2 && range[0] != null) ? range[0] : -1L;
        long to   = (range != null && range.length == 2 && range[1] != null) ? range[1] : -1L;
        com.hpp.accountantpro.ui.reports.executive.ExecutiveFinancialReportActivity.start(
                this, type, null, from, to, true);
    }

    private void openQuickVoucherSheet(String initialType) {
        if (currentUser != null && !currentUser.canCreateReceipt && !currentUser.canCreatePayment && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        QuickVoucherBottomSheet sheet = QuickVoucherBottomSheet.newInstance(initialType);
        sheet.setOnVoucherPostedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_quick_voucher");
    }

    private void openQuickExpenseSheet() {
        if (currentUser != null && !currentUser.canAddExpense && !currentUser.canCreatePayment && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_expense_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        QuickExpenseBottomSheet sheet = QuickExpenseBottomSheet.newInstance();
        sheet.setOnExpensePostedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_quick_expense");
    }

    private void openInvoiceReturnSheet(String invoiceId) {
        if (currentUser != null && !currentUser.canDoReturn && !currentUser.canDoPurchaseReturn && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_return_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        com.hpp.accountantpro.ui.sales.InvoiceReturnBottomSheet sheet = (invoiceId != null && !invoiceId.isEmpty())
                ? com.hpp.accountantpro.ui.sales.InvoiceReturnBottomSheet.newForInvoice(invoiceId)
                : com.hpp.accountantpro.ui.sales.InvoiceReturnBottomSheet.newGlobal();
        sheet.setOnReturnPostedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_invoice_return");
    }

    private void openCashTransferSheet() {
        if (currentUser != null && !currentUser.canTransferBoxes && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_transfer_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        com.hpp.accountantpro.ui.vouchers.CashTransferBottomSheet sheet =
                com.hpp.accountantpro.ui.vouchers.CashTransferBottomSheet.newInstance();
        sheet.setOnTransferCompletedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_cash_transfer");
    }

    private void openShiftClosingSheet() {
        if (currentUser != null && !currentUser.canCloseShift && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_close_shift_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentUser != null && currentUser.requireShiftOpening) {
            if (checkingShift) return;
            checkingShift = true;
            AppExecutors.get().io().execute(() -> {
                boolean open = com.hpp.accountantpro.data.AppDatabase.getDatabase(this).shiftDao()
                        .getOpenShiftForUserSync(currentUser.id) != null;
                runOnUiThread(() -> {
                    checkingShift = false;
                    if (isDestroyed() || isFinishing() || getSupportFragmentManager().isStateSaved()) return;
                    if (open) showClosingSheet();
                    else Toast.makeText(this,R.string.no_current_shift,Toast.LENGTH_SHORT).show();
                });
            });
        } else showClosingSheet();
    }

    private void showClosingSheet() {
        if (getSupportFragmentManager().findFragmentByTag("sheet_shift_closing") != null) return;
        com.hpp.accountantpro.ui.vouchers.ShiftClosingBottomSheet sheet =
                com.hpp.accountantpro.ui.vouchers.ShiftClosingBottomSheet.newInstance();
        sheet.setOnShiftClosedListener(() -> {
            if (viewModel != null) {
                if (isStaffHome()) binding.content.btnPeriodToday.performClick();
                viewModel.refreshCurrentFilter();
            }
        });
        sheet.show(getSupportFragmentManager(), "sheet_shift_closing");
    }

    void showExpiryBadge(com.hpp.accountantpro.utils.ExpiryNotice notice){
        NotificationHelper.localBadge(binding.viewNotifDot,notice.unread(this));
    }
    void openStockAuditSheet(boolean startOnExpiringTab) {
        if (currentUser != null && !currentUser.canEditStock && !currentUser.canAccessInventory && !currentUser.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_stock_edit_permission), Toast.LENGTH_SHORT).show();
            return;
        }
        com.hpp.accountantpro.ui.inventory.StockAuditBottomSheet sheet =
                com.hpp.accountantpro.ui.inventory.StockAuditBottomSheet.newInstance(startOnExpiringTab);
        sheet.setOnStockAuditCompletedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_stock_audit");
    }

    private void openDebtCollectionSheet() {
        com.hpp.accountantpro.ui.partners.DebtCollectionBottomSheet sheet =
                com.hpp.accountantpro.ui.partners.DebtCollectionBottomSheet.newInstance();
        sheet.setOnDebtUpdatedListener(() -> {
            if (viewModel != null) viewModel.refreshCurrentFilter();
        });
        sheet.show(getSupportFragmentManager(), "sheet_debt_collection");
    }

    private void setupFloatingBottomDock() {
        highlightFloatingDockHome();

        binding.dockHome.setOnClickListener(v -> {
            highlightFloatingDockHome();
            binding.mainScrollView.smoothScrollTo(0, 0);
        });

        boolean warehouse = StaffReports.category(currentUser)==3;
        boolean cashier = currentUser!=null && "CASHIER".equals(currentUser.roleCode);
        if (warehouse) {
            binding.ivDockSales.setImageResource(R.drawable.ic_shopping_cart);
            binding.tvDockSales.setText(R.string.purchases);
        }
        if (cashier) {
            binding.ivDockProducts.setImageResource(R.drawable.ic_assignment);
            binding.tvDockProducts.setText(R.string.dock_close_shift);
        }
        binding.dockSales.setOnClickListener(v -> {
            if (warehouse) { binding.content.cardQuickPurchase.performClick(); return; }
            if (currentUser.canOpenPOS || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, SalesActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.dockProducts.setOnClickListener(v -> {
            if (cashier) { openShiftClosingSheet(); return; }
            if (currentUser.canAccessInventory || currentUser.isSuperAdmin) {
                startActivity(new Intent(this, ProductListActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });

        binding.dockReports.setOnClickListener(v -> {
            if (StaffReports.allowed(currentUser)) {
                startActivity(new Intent(this, ReportsActivity.class));
            } else {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void highlightFloatingDockHome() {
        int activeColor = ContextCompat.getColor(this, R.color.primary_color);
        int mutedColor = ContextCompat.getColor(this, R.color.secondary_text_color);

        binding.dockHome.setBackgroundResource(R.drawable.bg_dock_item_active);
        binding.ivDockHome.setColorFilter(activeColor);
        binding.tvDockHome.setTextColor(activeColor);

        View[] others = {binding.dockSales, binding.dockProducts, binding.dockReports};
        ImageView[] icons = {binding.ivDockSales, binding.ivDockProducts, binding.ivDockReports};
        TextView[] labels = {binding.tvDockSales, binding.tvDockProducts, binding.tvDockReports};
        for (int i = 0; i < others.length; i++) {
            others[i].setBackgroundResource(0);
            icons[i].setColorFilter(mutedColor);
            labels[i].setTextColor(mutedColor);
        }
    }

    private String getToolbarShopTitle() {
        String shopName = prefsManager != null ? prefsManager.getString(PrefsManager.KEY_SHOP_NAME_AR, "").trim() : "";
        return !shopName.isEmpty() ? shopName : getString(R.string.app_name);
    }

    private void setupDemoBanner() {
        boolean isDemo = prefsManager.getBoolean(PrefsManager.KEY_IS_DEMO_MODE, false);
        binding.content.cardDemoBanner.setVisibility(isDemo ? View.VISIBLE : View.GONE);
        binding.content.btnClearDemoData.setOnClickListener(v -> {
            com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet sheet =
                    com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet.newInstance(
                            getString(R.string.confirm_clear_demo_title),
                            getString(R.string.confirm_clear_demo_msg),
                            getString(R.string.btn_clear_demo_data),
                            R.drawable.ic_delete,
                            true
                    );
            sheet.setOnConfirmListener(() ->
                    AppExecutors.get().io().execute(() -> {
                        DemoDataSeeder.clearDemoDataSync(this);
                        runOnUiThread(() -> {
                            binding.content.cardDemoBanner.setVisibility(View.GONE);
                            Toast.makeText(this, getString(R.string.msg_demo_cleared), Toast.LENGTH_LONG).show();
                            if (viewModel != null) viewModel.refreshCurrentFilter();
                        });
                    }));
            sheet.show(getSupportFragmentManager(), "sheet_clear_demo");
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isFinishing() || LocalSessionReset.pending(this)) return;
        deviceSessionWatcher.setOnAccessChanged(()->{
            if(!isFinishing() && !isDestroyed()){
                currentUser=SessionManager.getInstance(this).getCurrentUser();
                recreate();
            }
        });
        deviceSessionWatcher.start(this, this::handleRemoteSessionRevoked);
        bell = NotificationHelper.start(this,binding.viewNotifDot);
        if(viewModel!=null && viewModel.expiryNotice.getValue()!=null)showExpiryBadge(viewModel.expiryNotice.getValue());
        // P2-5: يديره AppSyncLifecycleManager
        com.hpp.accountantpro.sync.CloudSyncEngine.addSyncListener(cloudSyncRefreshListener);
        com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(this);
        com.hpp.accountantpro.sync.SyncManager.schedulePeriodicSync(this);
    }

    @Override
    protected void onStop() {
        binding.getRoot().removeCallbacks(deletionTick);
        deviceSessionWatcher.stop();
        if (bell!=null) { bell.remove(); bell=null; }
        // P2-5: يديره AppSyncLifecycleManager
        com.hpp.accountantpro.sync.CloudSyncEngine.removeSyncListener(cloudSyncRefreshListener);
        super.onStop();
    }


    private void refreshDashboardFromCloudSync() {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed() && this.viewModel != null) {
                this.viewModel.refreshCurrentFilter();
            }
        });
    }

    private void handleRemoteSessionRevoked(int reasonCode) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            deviceSessionWatcher.stop();
            com.hpp.accountantpro.sync.AppSyncLifecycleManager.stopAllOnLogout();
            prefsManager.saveBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC,false);
            SessionManager.getInstance(this).logout();
            try { com.google.firebase.auth.FirebaseAuth.getInstance().signOut(); }
            catch (RuntimeException ignored) {}
            int msgRes = (reasonCode == com.hpp.accountantpro.data.cloud.DeviceSessionWatcher.REASON_ACCOUNT_DISABLED)
                    ? R.string.err_account_disabled
                    : R.string.msg_device_removed_remotely;
            Toast.makeText(this, msgRes, Toast.LENGTH_LONG).show();
            Intent intent = new Intent(this, com.hpp.accountantpro.ui.auth.LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        if (isFinishing() || binding==null) return;
        Intent intent=getIntent();
        boolean company=intent.getBooleanExtra("openInbox",false);
        boolean inbox=company ? NotificationHelper.prefs(this).getString("session","").equals(intent.getStringExtra("session"))
                : "notifications".equals(intent.getStringExtra("screen"));
        intent.removeExtra("openInbox");
        intent.removeExtra("screen");
        if (inbox && getSupportFragmentManager().findFragmentByTag("sheet_notifications")==null)
            binding.btnNotifications.performClick();
    }

    private final Runnable deletionTick = this::refreshDeletion;
    private int deletionGeneration;
    private void refreshDeletion() {
        binding.getRoot().removeCallbacks(deletionTick);
        int generation=++deletionGeneration;
        String cid=NotificationHelper.company(this);
        if(currentUser==null || !currentUser.isSuperAdmin || cid==null || cid.isEmpty()) {
            binding.content.deletionWarning.setVisibility(View.GONE);
            return;
        }
        binding.getRoot().postDelayed(deletionTick, 300000);
        var fn=com.google.firebase.functions.FirebaseFunctions.getInstance()
                .getHttpsCallable("requestCompanyDeletion");
        java.util.Map<String,Object> args=new java.util.HashMap<>();
        args.put("action","status");
        args.put("companyId",cid);
        fn.call(args).addOnSuccessListener(this,result->{
            if(generation!=deletionGeneration || !cid.equals(NotificationHelper.company(this)))return;
            var row=(java.util.Map<?,?>)result.getData();
            var ui=binding.content;
            boolean active=Boolean.TRUE.equals(row.get("canCancel"));
            ui.deletionWarning.setVisibility(active?View.VISIBLE:View.GONE);
            if(!active)return;
            long due=((Number)row.get("due")).longValue();
            ui.deletionDays.setText(getString(R.string.scheduled_days,((Number)row.get("days")).intValue(),
                    java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(due))));
            ui.cancelDeletion.setEnabled(true);
            ui.cancelDeletion.setOnClickListener(v->{
                v.setEnabled(false);
                var cancel=new java.util.HashMap<>(args);
                cancel.put("action","cancel");
                cancel.put("requestId",row.get("requestId"));
                fn.call(cancel).addOnCompleteListener(this,task->{
                    v.setEnabled(true);
                    if(task.isSuccessful())ui.deletionWarning.setVisibility(View.GONE);
                    else android.widget.Toast.makeText(this,R.string.delete_failed,android.widget.Toast.LENGTH_LONG).show();
                    refreshDeletion();
                });
            });
            ui.deleteNow.setOnClickListener(v->new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_now).setMessage(R.string.delete_warning)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(dialog,which)->{
                    var url=android.net.Uri.parse("https://safi-hpp.web.app/help/delete-account.html").buildUpon()
                            .appendQueryParameter("lang",getResources().getConfiguration().locale.getLanguage())
                            .fragment(cid).build();
                    try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,url)); }
                    catch(android.content.ActivityNotFoundException ex) {
                        android.widget.Toast.makeText(this,url.toString(),android.widget.Toast.LENGTH_LONG).show();
                    }
                }).show());
        });
    }
}
