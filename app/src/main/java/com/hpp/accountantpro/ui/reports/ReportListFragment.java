package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.hpp.accountantpro.ui.base.BasicActivity;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.FragmentReportListBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class ReportListFragment extends Fragment {

    private FragmentReportListBinding binding;
    private boolean showSummary;
    private int categoryIndex;
    private ReportsViewModel viewModel;
    private ReportsViewModel sharedViewModel;
    private ReportAdapter adapter;

    private com.hpp.accountantpro.data.entities.User user;
    private boolean hasStaff;
    private int personal;
    private long fromDate;
    private long toDate;

    public static ReportListFragment newInstance(int index) {
        ReportListFragment f = new ReportListFragment();
        Bundle args = new Bundle();
        args.putInt("INDEX", index);
        f.setArguments(args);
        return f;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle saved) {
        binding = FragmentReportListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle saved) {
        if (getArguments() != null) categoryIndex = getArguments().getInt("INDEX");

        viewModel = new ViewModelProvider(this).get(ReportsViewModel.class);
        sharedViewModel = new ViewModelProvider(requireActivity()).get(ReportsViewModel.class);

        user = com.hpp.accountantpro.utils.SessionManager.getInstance(requireContext()).getCurrentUser();
        personal = com.hpp.accountantpro.utils.StaffReports.category(user);
        if (personal == 3) ((View)binding.tvTotalAmount.getParent()).setVisibility(View.GONE);
        initDefaultDates();
        setupRecyclerView();
        if (categoryIndex==4 && com.hpp.accountantpro.sync.ShiftSync.supervisor(user)) {
            com.hpp.accountantpro.data.AppDatabase.getDatabase(requireContext()).userDao()
                    .hasStaff(user.isSuperAdmin ? user.id : "").observe(getViewLifecycleOwner(),present -> {
                if (hasStaff==Boolean.TRUE.equals(present)) return;
                hasStaff = Boolean.TRUE.equals(present);
                setupRecyclerView();
                adapter.filter(binding.etSearchReport.getText().toString());
                checkEmptyState();
            });
        }
        setupListeners();
        showSummary = categoryIndex!=4 && (personal != 0 || BasicActivity.isAdvancedMode(requireContext()));
        if (showSummary) {
            binding.summaryCountLabel.setText(personal != 0 ? R.string.summary_rows :
                    categoryIndex==0 ? R.string.summary_accounts : categoryIndex==3 ? R.string.summary_stock : R.string.summary_invoices);
            binding.summaryAmountLabel.setText(categoryIndex==0 ? R.string.total_debit :
                    categoryIndex==1 ? R.string.summary_sale : categoryIndex==2 ? R.string.summary_purchase : R.string.easy_stock_valuation);
            setupSummaryObservers();
        }
        else binding.categorySummary.setVisibility(View.GONE);

        sharedViewModel.getSharedDateRange().observe(getViewLifecycleOwner(), range -> {
            if (range != null && range.length == 2) {
                fromDate = range[0];
                toDate = range[1];
                updateDateFields();
                if (showSummary) viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
            }
        });

    }

    private void initDefaultDates() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        toDate = cal.getTimeInMillis();

        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        fromDate = cal.getTimeInMillis();
        updateDateFields();
    }

    private void updateDateFields() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        binding.etDateFrom.setText(sdf.format(new Date(fromDate)));
        binding.etDateTo.setText(sdf.format(new Date(toDate)));
    }

    private void setupRecyclerView() {
        List<ReportItem> items = getReportsForCategory(categoryIndex);
        adapter = new ReportAdapter(items, this::openReportDetails);
        com.hpp.accountantpro.ui.base.WindowGrid.install(binding.rvReportsList, 320, 3);
        binding.rvReportsList.setAdapter(adapter);
        checkEmptyState();
    }

    private void setupListeners() {
        binding.etSearchReport.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s != null ? s.toString() : "");
                checkEmptyState();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        View.OnClickListener dateClickListener = v -> showDateRangePicker();
        binding.etDateFrom.setOnClickListener(dateClickListener);
        binding.etDateTo.setOnClickListener(dateClickListener);
    }

    private void showDateRangePicker() {
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(getString(R.string.title_select_report_period))
                .setSelection(new Pair<>(fromDate, toDate))
                .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection.first != null && selection.second != null) {
                fromDate = utcPickerDayToLocalMillis(selection.first, false);
                toDate = utcPickerDayToLocalMillis(selection.second, true);
                updateDateFields();
                if (showSummary) viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
            }
        });

        picker.show(getParentFragmentManager(), "DATE_PICKER");
    }

    private long utcPickerDayToLocalMillis(long utcMillis, boolean endOfDay) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);
        Calendar local = Calendar.getInstance();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
                endOfDay ? 23 : 0, endOfDay ? 59 : 0, endOfDay ? 59 : 0);
        local.set(Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return local.getTimeInMillis();
    }

    private void setupSummaryObservers() {
        viewModel.getCategoryTotalAmount().observe(getViewLifecycleOwner(), amount ->
                binding.tvTotalAmount.setText(String.format(Locale.US, "%,.2f", amount != null ? amount : 0.0)));

        viewModel.getCategoryTotalCount().observe(getViewLifecycleOwner(), count ->
                binding.tvTotalCount.setText(String.format(Locale.US, "%d", count != null ? count : 0)));
    }

    private void checkEmptyState() {
        if (adapter.isEmpty()) {
            binding.rvReportsList.setVisibility(View.GONE);
            binding.layoutEmptyReports.setVisibility(View.VISIBLE);
        } else {
            binding.rvReportsList.setVisibility(View.VISIBLE);
            binding.layoutEmptyReports.setVisibility(View.GONE);
        }
    }

    private void openReportDetails(ReportItem item) {
        if (item == null || item.reportType == null) return;
        if(java.util.Arrays.asList("ASSISTANT","PARTNER_IMPORT","IMPORT","BANK","AGING","LOTS","SYNC","DEVICES","APPROVALS","QUOTES","METRICS","PROFIT_CHANGE","PAYROLL","COMMISSION","COUNT_SHEET","ASSETS","CENTERS","INSTALLMENTS","FORECAST","REORDER","IDLE_STOCK","STAFF_HISTORY").contains(item.reportType)){
            OperationalDetailActivity.launch(requireActivity(),item.reportType,0,0);
            return;
        }
        if ("PERIOD".equals(item.reportType)) { PeriodReview.open(requireActivity()); return; }
        if ("REVIEW".equals(item.reportType)) {
            LedgerReview.open(requireActivity());
            return;
        }
        if (personal != 0 || com.hpp.accountantpro.ui.reports.executive.OperationsReport.managerMode(item.reportType)) {
            if ("X".equals(item.reportType)) {
                JournalEntriesActivity.openShift(requireContext(),null,item.title);
                return;
            }
            com.hpp.accountantpro.ui.reports.executive.OperationsReport.open(requireContext(), item, fromDate, toDate);
            return;
        }
        if ("OPEN_STATEMENT".equals(item.reportType)) {
            com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openStatement(requireContext(), null, null, getString(R.string.account_statement), fromDate, toDate);
            return;
        }
        if ("OPEN_JOURNALS".equals(item.reportType)) {
            startActivity(new Intent(requireContext(), JournalEntriesActivity.class));
            return;
        }
        if ("OPEN_STOCK_CARD".equals(item.reportType)) {
            startActivity(new Intent(requireContext(), StockCardActivity.class));
            return;
        }

        Map<String, Integer> frIndex = new HashMap<>();
        frIndex.put("BALANCE_SHEET", FinancialReportsActivity.REPORT_BALANCE_SHEET);
        frIndex.put("CASH_FLOW", FinancialReportsActivity.REPORT_CASH_FLOW);
        frIndex.put("VAT_REPORT", FinancialReportsActivity.REPORT_VAT);
        frIndex.put("PROFITS", FinancialReportsActivity.REPORT_PROFITS);
        frIndex.put("EXPENSES", FinancialReportsActivity.REPORT_EXPENSES);
        frIndex.put("PRODUCT_PROFIT", FinancialReportsActivity.REPORT_PRODUCT_PROFIT);
        frIndex.put("INCOME_STATEMENT", FinancialReportsActivity.REPORT_INCOME_STATEMENT);
        frIndex.put("TRIAL_BALANCE", FinancialReportsActivity.REPORT_TRIAL_BALANCE);
        frIndex.put("SALES_CUSTOMER", FinancialReportsActivity.REPORT_SALES_CUSTOMER);
        frIndex.put("SALES_ITEM", FinancialReportsActivity.REPORT_SALES_ITEM);
        frIndex.put("PURCHASE_SUPPLIER", FinancialReportsActivity.REPORT_PURCHASE_SUPPLIER);
        frIndex.put("PURCHASE_ITEM", FinancialReportsActivity.REPORT_PURCHASE_ITEM);
        frIndex.put("STOCK_VALUATION", FinancialReportsActivity.REPORT_STOCK_VALUATION);
        frIndex.put("STOCK_LOW", FinancialReportsActivity.REPORT_STOCK_LOW);

        Integer idx = frIndex.get(item.reportType);
        if (idx != null) {
            com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openFinancialReport(requireContext(), idx, fromDate, toDate);
        }
    }

    private List<ReportItem> getReportsForCategory(int index) {
        List<ReportItem> list = new ArrayList<>();
        if (!com.hpp.accountantpro.utils.StaffReports.allowed(user)) return list;
        if (index == 1 && com.hpp.accountantpro.ui.sales.QuoteSheet.allowed(requireContext()))
            list.add(new ReportItem(getString(R.string.q99_title),getString(R.string.q99_desc),R.drawable.ic_receipt,"QUOTES"));
        if (index == 4 && CommissionReview.allowed(user))
            list.add(new ReportItem(getString(R.string.com84_title),getString(R.string.com84_desc),R.drawable.ic_person,"COMMISSION"));
        if (index == 4 && CenterReport.allowed(user) && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
            list.add(new ReportItem(getString(R.string.fa_title),getString(R.string.fa_desc),R.drawable.ic_account_balance,"ASSETS"));
        if (index == 4 && CenterReport.allowed(user) && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
            list.add(new ReportItem(getString(R.string.cc103_title),getString(R.string.cc103_desc),R.drawable.ic_account_balance,"CENTERS"));
        if (index == 4 && ProfitComparison.allowed(user))
            list.add(new ReportItem(getString(R.string.kpi97_title),getString(R.string.kpi97_desc),R.drawable.ic_trending_up,"METRICS"));
        if (index == 4 && CashForecast.allowed(user))
            list.add(new ReportItem(getString(R.string.bank_title),getString(R.string.bank_desc),R.drawable.ic_account_balance,"BANK"));
        if (index == 4 && CashForecast.allowed(user))
            list.add(new ReportItem(getString(R.string.age_title),getString(R.string.age_desc),R.drawable.ic_account_balance,"AGING"));
        if (index == 4 && CashForecast.allowed(user))
            list.add(new ReportItem(getString(R.string.i102_title),getString(R.string.i102_desc),R.drawable.ic_receipt,"INSTALLMENTS"));
        if (index == 4 && CashForecast.allowed(user))
            list.add(new ReportItem(getString(R.string.cash95_title),getString(R.string.cash95_desc),R.drawable.ic_receipt,"FORECAST"));
        if (index == 4 && LocalAssistant.allowed(user))
            list.add(new ReportItem(getString(R.string.ask_title),getString(R.string.ask_hint),R.drawable.ic_trending_up,"ASSISTANT"));
        if (index == 4 && user!=null && user.isSuperAdmin)
            list.add(new ReportItem(getString(R.string.pi_title),getString(R.string.pi_desc),R.drawable.ic_account_balance,"PARTNER_IMPORT"));
        if (index == 3 && user!=null && user.isSuperAdmin)
            list.add(new ReportItem(getString(R.string.imp_title),getString(R.string.imp_desc),R.drawable.ic_inventory,"IMPORT"));
        if (index == 3 && ReorderReport.allowed(user))
            list.add(new ReportItem(getString(R.string.order94_title),getString(R.string.order94_desc),R.drawable.ic_shopping_cart,"REORDER"));
        if (index == 3 && IdleReport.allowed(user))
            list.add(new ReportItem(getString(R.string.idle83_title),getString(R.string.idle83_desc),R.drawable.ic_inventory,"IDLE_STOCK"));
        if (index == 3 && StockCountReport.allowed(user))
            list.add(new ReportItem(getString(R.string.lot_title),getString(R.string.lot_desc),R.drawable.ic_inventory,"LOTS"));
        if (index == 3 && StockCountReport.allowed(user))
            list.add(new ReportItem(getString(R.string.count80_title),getString(R.string.count80_desc),R.drawable.ic_inventory,"COUNT_SHEET"));
        if (personal != 0) {
            if (index != personal) return list;
            int title = personal == 3 ? R.string.personal_item : personal == 2 ? R.string.personal_purchases_chart : R.string.personal_sales_chart;
            list.add(new ReportItem(getString(title),getString(R.string.personal_period),R.drawable.ic_assessment,"ACTIVITY"));
            if ("SALES_REP".equals(user.roleCode))
                list.add(new ReportItem(getString(R.string.personal_customer),getString(R.string.personal_period),R.drawable.ic_person,"CUSTOMER"));
            if (user.requireShiftOpening) {
                list.add(new ReportItem(getString(R.string.personal_x),user.fullName,R.drawable.ic_receipt,"X"));
                list.add(new ReportItem(getString(R.string.personal_z),getString(R.string.personal_period),R.drawable.ic_assignment,"Z"));
            }
            return list;
        }
        if (index == 0) {
            boolean advanced = com.hpp.accountantpro.ui.base.BasicActivity.isAdvancedMode(requireContext());
            list.add(new ReportItem(getString(R.string.report_income_statement_title), getString(R.string.report_income_statement_desc), R.drawable.ic_trending_up, "INCOME_STATEMENT"));
            list.add(new ReportItem(getString(R.string.account_statement), getString(R.string.report_account_statement_desc), R.drawable.ic_receipt, "OPEN_STATEMENT"));
            if (advanced) {
                list.add(new ReportItem(getString(R.string.trial_balance), getString(R.string.report_trial_balance_desc), R.drawable.ic_account_balance, "TRIAL_BALANCE"));
                list.add(new ReportItem(getString(R.string.report_journal_entries_title), getString(R.string.report_journal_entries_desc), R.drawable.ic_assignment, "OPEN_JOURNALS"));
            }
            list.add(new ReportItem(getString(R.string.fr_report_bs_title), getString(R.string.fr_report_bs_desc), R.drawable.ic_account_balance, "BALANCE_SHEET"));
            list.add(new ReportItem(getString(R.string.fr_report_cf_title), getString(R.string.fr_report_cf_desc), R.drawable.ic_trending_up, "CASH_FLOW"));
            list.add(new ReportItem(getString(R.string.fr_report_vat_title), getString(R.string.fr_report_vat_desc), R.drawable.ic_receipt, "VAT_REPORT"));
            list.add(new ReportItem(getString(R.string.fr_report_pf_title), getString(R.string.fr_report_pf_desc), R.drawable.ic_assignment, "PROFITS"));
            list.add(new ReportItem(getString(R.string.fr_report_exp_title), getString(R.string.fr_report_exp_desc), R.drawable.ic_assignment, "EXPENSES"));
            list.add(new ReportItem(getString(R.string.fr_report_pp_title), getString(R.string.fr_report_pp_desc), R.drawable.ic_trending_up, "PRODUCT_PROFIT"));
        } else if (index == 4) {
            if (ProfitComparison.allowed(user))
                list.add(new ReportItem(getString(R.string.change90_title),getString(R.string.change90_desc),R.drawable.ic_trending_up,"PROFIT_CHANGE"));
            if (PayrollSheet.allowed(user) && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
                list.add(new ReportItem(getString(R.string.pay85_title),getString(R.string.pay85_desc),R.drawable.ic_person,"PAYROLL"));
            if (StaffHistory.allowed(user) && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
                list.add(new ReportItem(getString(R.string.staff81_title),getString(R.string.staff81_desc),R.drawable.ic_person,"STAFF_HISTORY"));
            if (LedgerReview.allowed(user) && com.hpp.accountantpro.sync.ShiftSync.supervisor(user)
                    && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
                list.add(new ReportItem(getString(R.string.period_title),getString(R.string.period_desc),R.drawable.ic_assignment,"PERIOD"));
            if (com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext())) {
                if (LedgerReview.allowed(user))
                    list.add(new ReportItem(getString(R.string.sc_title),getString(R.string.sc_desc),R.drawable.ic_assignment,"SYNC"));
                if (StaffHistory.allowed(user))
                    list.add(new ReportItem(getString(R.string.sc_devices),getString(R.string.sc_details),R.drawable.ic_person,"DEVICES"));
            }
            if (ApprovalCenter.allowed(user) && com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(requireContext()))
                list.add(new ReportItem(getString(R.string.ap_title),getString(R.string.ap_desc),R.drawable.ic_assignment,"APPROVALS"));
            if (LedgerReview.allowed(user))
                list.add(new ReportItem(getString(R.string.review_center),getString(R.string.review_desc),R.drawable.ic_assignment,"REVIEW"));
            if (hasStaff && com.hpp.accountantpro.sync.ShiftSync.supervisor(user)) {
                list.add(new ReportItem(getString(R.string.ops_shifts),"الفتح والإغلاق والفروقات وقيود كل وردية",R.drawable.ic_assignment,"SHIFTS"));
                list.add(new ReportItem(getString(R.string.ops_handovers),"التسليم المباشر والعهد المعلقة والمعتمدة",R.drawable.ic_receipt,"HANDOVERS"));
                list.add(new ReportItem(getString(R.string.ops_users),"المستندات وحركة المخزون وسجل النشاط",R.drawable.ic_person,"USERS"));
            }
        } else if (index == 1) {
            list.add(new ReportItem(getString(R.string.report_sales_by_customer_title), getString(R.string.report_sales_by_customer_desc), R.drawable.ic_person, "SALES_CUSTOMER"));
            list.add(new ReportItem(getString(R.string.report_sales_by_item_title), getString(R.string.report_sales_by_item_desc), R.drawable.ic_shopping_bag, "SALES_ITEM"));
        } else if (index == 2) {
            list.add(new ReportItem(getString(R.string.report_purchases_by_supplier_title), getString(R.string.report_purchases_by_supplier_desc), R.drawable.ic_local_shipping, "PURCHASE_SUPPLIER"));
            list.add(new ReportItem(getString(R.string.report_purchases_by_item_title), getString(R.string.report_purchases_by_item_desc), R.drawable.ic_shopping_cart, "PURCHASE_ITEM"));
        } else if (index == 3) {
            list.add(new ReportItem(getString(R.string.report_stock_valuation_title), getString(R.string.report_stock_valuation_desc), R.drawable.ic_inventory, "STOCK_VALUATION"));
            list.add(new ReportItem(getString(R.string.report_low_stock_title), getString(R.string.report_low_stock_desc), R.drawable.ic_warning, "STOCK_LOW"));
            list.add(new ReportItem(getString(R.string.fr_report_sc_title), getString(R.string.fr_report_sc_desc), R.drawable.ic_receipt, "OPEN_STOCK_CARD"));
        }
        if (!BasicActivity.isAdvancedMode(requireContext())) {
            list.removeIf(item -> {
                int[] labels = MerchantReports.labels(item.reportType);
                if (labels == null) return !"ASSISTANT".equals(item.reportType) && !"PARTNER_IMPORT".equals(item.reportType) && !"IMPORT".equals(item.reportType) && !"BANK".equals(item.reportType) && !"AGING".equals(item.reportType) && !"LOTS".equals(item.reportType) && !"SYNC".equals(item.reportType) && !"DEVICES".equals(item.reportType) && !"APPROVALS".equals(item.reportType) && !"ASSETS".equals(item.reportType) && !"CENTERS".equals(item.reportType) && !"INSTALLMENTS".equals(item.reportType) && !"QUOTES".equals(item.reportType) && !"METRICS".equals(item.reportType) && !"FORECAST".equals(item.reportType) && !"REORDER".equals(item.reportType) && !"PROFIT_CHANGE".equals(item.reportType) && !"PAYROLL".equals(item.reportType) && !"COMMISSION".equals(item.reportType) && !"IDLE_STOCK".equals(item.reportType) && !"STAFF_HISTORY".equals(item.reportType) && !"REVIEW".equals(item.reportType) && !"COUNT_SHEET".equals(item.reportType)
                        && !com.hpp.accountantpro.ui.reports.executive.OperationsReport.managerMode(item.reportType);
                item.title = getString(labels[0]);
                item.description = getString(labels[1]);
                return false;
            });
        }
        return list;
    }
}
