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
import androidx.recyclerview.widget.LinearLayoutManager;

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
    private int categoryIndex;
    private ReportsViewModel viewModel;
    private ReportsViewModel sharedViewModel;
    private ReportAdapter adapter;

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

        initDefaultDates();
        setupRecyclerView();
        setupListeners();
        setupSummaryObservers();

        sharedViewModel.getSharedDateRange().observe(getViewLifecycleOwner(), range -> {
            if (range != null && range.length == 2) {
                fromDate = range[0];
                toDate = range[1];
                updateDateFields();
                viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
            }
        });

        viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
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
        binding.rvReportsList.setLayoutManager(new LinearLayoutManager(requireContext()));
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
                viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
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
        if ("OPEN_STATEMENT".equals(item.reportType)) {
            startActivity(new Intent(requireContext(), AccountStatementActivity.class));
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
            Intent frIntent = new Intent(requireContext(), FinancialReportsActivity.class);
            frIntent.putExtra(FinancialReportsActivity.EXTRA_REPORT_INDEX, idx);
            frIntent.putExtra(FinancialReportsActivity.EXTRA_FROM_DATE, fromDate);
            frIntent.putExtra(FinancialReportsActivity.EXTRA_TO_DATE, toDate);
            startActivity(frIntent);
        }
    }

    private List<ReportItem> getReportsForCategory(int index) {
        List<ReportItem> list = new ArrayList<>();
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
        return list;
    }
}
