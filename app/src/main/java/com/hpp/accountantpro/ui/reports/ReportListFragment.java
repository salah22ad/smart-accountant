package com.hpp.accountantpro.ui.reports;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.FragmentReportListBinding;
import com.hpp.accountantpro.utils.PdfReportManager;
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
    private PdfReportManager pdfManager;
    private ReportAdapter adapter;

    // متغيرات الفلتر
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
        pdfManager = new PdfReportManager(requireContext());

        // 1. تهيئة التواريخ الافتراضية (الشهر الحالي)
        initDefaultDates();

        // 2. إعداد القائمة
        setupRecyclerView();

        // 3. إعداد مستمعي الأحداث (بحث، تاريخ)
        setupListeners();

        // 4. مراقبة بيانات الملخص (Summary Card)
        setupSummaryObservers();

        // تحديث الملخص لأول مرة
        viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
    }

    private void initDefaultDates() {
        Calendar cal = Calendar.getInstance();
        toDate = cal.getTimeInMillis(); // اليوم

        cal.set(Calendar.DAY_OF_MONTH, 1); // بداية الشهر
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
        // أ. البحث
        binding.etSearchReport.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
                checkEmptyState();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        // ب. اختيار التاريخ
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

                // تحديث الملخص المالي بناءً على التاريخ الجديد
                viewModel.calculateCategorySummary(categoryIndex, fromDate, toDate);
            }
        });

        picker.show(getParentFragmentManager(), "DATE_PICKER");
    }

    private void setupSummaryObservers() {
        viewModel.getCategoryTotalAmount().observe(getViewLifecycleOwner(), amount ->
                binding.tvTotalAmount.setText(String.format("%,.2f", amount)));

        viewModel.getCategoryTotalCount().observe(getViewLifecycleOwner(), count ->
                binding.tvTotalCount.setText(String.valueOf(count)));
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

    private void generateReport(ReportItem item) {
        // استخدام التواريخ المحددة من الواجهة
        viewModel.getReportData(item.reportType, fromDate, toDate).observe(getViewLifecycleOwner(), data -> {
            if (data != null && !data.isEmpty()) {
                String[] headers = getHeadersForReport(item.reportType);
                pdfManager.createReportPdf(item.title, headers, data);
            } else {
                Toast.makeText(getContext(), getString(R.string.msg_no_data_in_period), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // --- بيانات ثابتة ---
    private String[] getHeadersForReport(String type) {
        switch (type) {
            case "SALES_CUSTOMER": return new String[]{getString(R.string.col_customer), getString(R.string.col_invoices), getString(R.string.total)};
            case "SALES_ITEM": return new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
            case "PURCHASE_SUPPLIER": return new String[]{getString(R.string.col_supplier), getString(R.string.col_invoices), getString(R.string.total)};
            case "PURCHASE_ITEM": return new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
            case "STOCK_VALUATION": return new String[]{getString(R.string.col_item), getString(R.string.col_available), getString(R.string.col_value)};
            case "STOCK_LOW": return new String[]{getString(R.string.col_item), getString(R.string.col_current), getString(R.string.col_minimum)};
            default: return new String[]{getString(R.string.description), getString(R.string.col_count), getString(R.string.col_value)};
        }
    }

    private List<ReportItem> getReportsForCategory(int index) {
        List<ReportItem> list = new ArrayList<>();
        if (index == 1) { // مبيعات
            list.add(new ReportItem(getString(R.string.report_sales_by_customer_title), getString(R.string.report_sales_by_customer_desc), R.drawable.ic_person, "SALES_CUSTOMER"));
            list.add(new ReportItem(getString(R.string.report_sales_by_item_title), getString(R.string.report_sales_by_item_desc), R.drawable.ic_shopping_bag, "SALES_ITEM"));
        } else if (index == 2) { // مشتريات
            list.add(new ReportItem(getString(R.string.report_purchases_by_supplier_title), getString(R.string.report_purchases_by_supplier_desc), R.drawable.ic_person, "PURCHASE_SUPPLIER"));
            list.add(new ReportItem(getString(R.string.report_purchases_by_item_title), getString(R.string.report_purchases_by_item_desc), R.drawable.ic_shopping_cart, "PURCHASE_ITEM"));
        } else if (index == 3) { // مخازن
            list.add(new ReportItem(getString(R.string.report_stock_valuation_title), getString(R.string.report_stock_valuation_desc), R.drawable.ic_hash, "STOCK_VALUATION"));
            list.add(new ReportItem(getString(R.string.report_low_stock_title), getString(R.string.report_low_stock_desc), R.drawable.ic_security, "STOCK_LOW"));
        }
        return list;
    }
}