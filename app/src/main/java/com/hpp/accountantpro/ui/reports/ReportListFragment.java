package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.FragmentReportListBinding;
import com.hpp.accountantpro.utils.PdfReportManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ReportListFragment extends Fragment {

    private FragmentReportListBinding binding;
    private int categoryIndex;
    private ReportsViewModel viewModel;
    private ReportsViewModel sharedViewModel;
    private PdfReportManager pdfManager;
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
        pdfManager = new PdfReportManager(requireContext());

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
        toDate = cal.getTimeInMillis();
        cal.set(Calendar.DAY_OF_MONTH, 1);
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
        adapter = new ReportAdapter(items, this::generateReport);
        binding.rvReportsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvReportsList.setAdapter(adapter);
        checkEmptyState();
    }

    private void setupListeners() {
        binding.etSearchReport.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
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
                fromDate = selection.first;
                toDate = selection.second;
                updateDateFields();
                viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
            }
        });

        picker.show(getParentFragmentManager(), "DATE_PICKER");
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

    // P1-8: مرجع لآخر LiveData مُراقب لمنع تراكم المراقبين عند كل نقرة
    private androidx.lifecycle.LiveData<java.util.List<com.hpp.accountantpro.data.dao.ReportsDao.ReportRow>> lastReportLiveData;

    private void generateReport(ReportItem item) {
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

        // Batch 9: التقارير المالية تفتح الشاشة مباشرة على التقرير المطلوب
        java.util.Map<String, Integer> frIndex = new java.util.HashMap<>();
        frIndex.put("BALANCE_SHEET", 0);
        frIndex.put("CASH_FLOW", 1);
        frIndex.put("VAT_REPORT", 2);
        frIndex.put("PROFITS", 3);
        if (frIndex.containsKey(item.reportType)) {
            Intent frIntent = new Intent(requireContext(), FinancialReportsActivity.class);
            frIntent.putExtra(FinancialReportsActivity.EXTRA_REPORT_INDEX, frIndex.get(item.reportType));
            startActivity(frIntent);
            return;
        }

        if (lastReportLiveData != null) {
            lastReportLiveData.removeObservers(getViewLifecycleOwner()); // P1-8
        }
        lastReportLiveData = viewModel.getReportData(item.reportType, fromDate, toDate);
        lastReportLiveData.observe(getViewLifecycleOwner(), data -> {
            if (data != null && !data.isEmpty()) {
                String[] headers = getHeadersForReport(item.reportType);
                File pdf = pdfManager.createReportPdfFile(item.title, headers, data);
                if (pdf != null) {
                    sharePdf(pdf);
                }
            } else {
                Toast.makeText(getContext(), getString(R.string.msg_no_data_in_period), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void sharePdf(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(requireContext(), requireContext().getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.title_open_report)));
        } catch (Exception e) {
            Toast.makeText(getContext(), getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }

    private String[] getHeadersForReport(String type) {
        switch (type) {
            case "TRIAL_BALANCE": return new String[]{getString(R.string.col_account), getString(R.string.debit_short), getString(R.string.credit_short_label)};
            case "INCOME_STATEMENT": return new String[]{getString(R.string.col_account), getString(R.string.col_count), getString(R.string.col_value)};
            case "SALES_CUSTOMER": return new String[]{getString(R.string.col_customer), getString(R.string.col_invoices), getString(R.string.total)};
            case "SALES_ITEM": return new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
            case "PURCHASE_SUPPLIER": return new String[]{getString(R.string.col_supplier), getString(R.string.col_invoices), getString(R.string.total)};
            case "PURCHASE_ITEM": return new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
            case "STOCK_VALUATION": return new String[]{getString(R.string.col_item), getString(R.string.col_available), getString(R.string.col_value)};
            case "STOCK_LOW": return new String[]{getString(R.string.col_item), getString(R.string.col_current), getString(R.string.col_minimum)};
            case "EXPENSES": return new String[]{getString(R.string.col_account), getString(R.string.col_count), getString(R.string.col_value)};
            case "PRODUCT_PROFIT": return new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.col_value)};
            default: return new String[]{getString(R.string.description), getString(R.string.col_count), getString(R.string.col_value)};
        }
    }

    private List<ReportItem> getReportsForCategory(int index) {
        List<ReportItem> list = new ArrayList<>();
        if (index == 0) { // مالية
            boolean advanced = com.hpp.accountantpro.ui.base.BasicActivity.isAdvancedMode(requireContext());
            list.add(new ReportItem(getString(R.string.report_income_statement_title), getString(R.string.report_income_statement_desc), R.drawable.ic_trending_up, "INCOME_STATEMENT"));
            list.add(new ReportItem(getString(R.string.account_statement), getString(R.string.report_account_statement_desc), R.drawable.ic_receipt, "OPEN_STATEMENT"));
            if (advanced) {
                list.add(new ReportItem(getString(R.string.trial_balance), getString(R.string.report_trial_balance_desc), R.drawable.ic_account_balance, "TRIAL_BALANCE"));
                list.add(new ReportItem(getString(R.string.report_journal_entries_title), getString(R.string.report_journal_entries_desc), R.drawable.ic_assignment, "OPEN_JOURNALS"));
            }
            // Batch 9: التقارير المالية الجديدة (نصوصها من الموارد حصراً)
            list.add(new ReportItem(getString(R.string.fr_report_bs_title), getString(R.string.fr_report_bs_desc), R.drawable.ic_account_balance, "BALANCE_SHEET"));
            list.add(new ReportItem(getString(R.string.fr_report_cf_title), getString(R.string.fr_report_cf_desc), R.drawable.ic_trending_up, "CASH_FLOW"));
            list.add(new ReportItem(getString(R.string.fr_report_vat_title), getString(R.string.fr_report_vat_desc), R.drawable.ic_receipt, "VAT_REPORT"));
            list.add(new ReportItem(getString(R.string.fr_report_pf_title), getString(R.string.fr_report_pf_desc), R.drawable.ic_assignment, "PROFITS"));
            list.add(new ReportItem(getString(R.string.fr_report_exp_title), getString(R.string.fr_report_exp_desc), R.drawable.ic_assignment, "EXPENSES"));
            list.add(new ReportItem(getString(R.string.fr_report_pp_title), getString(R.string.fr_report_pp_desc), R.drawable.ic_trending_up, "PRODUCT_PROFIT"));
        } else if (index == 1) { // مبيعات
            list.add(new ReportItem(getString(R.string.report_sales_by_customer_title), getString(R.string.report_sales_by_customer_desc), R.drawable.ic_person, "SALES_CUSTOMER"));
            list.add(new ReportItem(getString(R.string.report_sales_by_item_title), getString(R.string.report_sales_by_item_desc), R.drawable.ic_shopping_bag, "SALES_ITEM"));
        } else if (index == 2) { // مشتريات
            list.add(new ReportItem(getString(R.string.report_purchases_by_supplier_title), getString(R.string.report_purchases_by_supplier_desc), R.drawable.ic_local_shipping, "PURCHASE_SUPPLIER"));
            list.add(new ReportItem(getString(R.string.report_purchases_by_item_title), getString(R.string.report_purchases_by_item_desc), R.drawable.ic_shopping_cart, "PURCHASE_ITEM"));
        } else if (index == 3) { // مخازن
            list.add(new ReportItem(getString(R.string.report_stock_valuation_title), getString(R.string.report_stock_valuation_desc), R.drawable.ic_inventory, "STOCK_VALUATION"));
            list.add(new ReportItem(getString(R.string.report_low_stock_title), getString(R.string.report_low_stock_desc), R.drawable.ic_warning, "STOCK_LOW"));
            list.add(new ReportItem(getString(R.string.fr_report_sc_title), getString(R.string.fr_report_sc_desc), R.drawable.ic_receipt, "OPEN_STOCK_CARD"));
        }
        return list;
    }
}
