package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.models.TransactionRow;
import com.hpp.accountantpro.databinding.ActivityAccountStatementBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AccountStatementActivity extends BasicActivity {

    public static final String EXTRA_PARTNER_ID = "PARTNER_ID";
    public static final String EXTRA_ACCOUNT_ID = "ACCOUNT_ID";
    public static final String EXTRA_TITLE = "EXTRA_TITLE";

    private ActivityAccountStatementBinding binding;
    private ReportsViewModel viewModel;
    private StatementAdapter adapter;

    private String selectedPartnerId;
    private String selectedAccountId;
    private long fromDate;
    private long toDate;

    private List<Partner> partnersCache = new ArrayList<>();
    private ReportsViewModel.StatementData currentData;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountStatementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(ReportsViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.account_statement), R.drawable.ic_back_arrow, null);

        selectedPartnerId = getIntent().getStringExtra(EXTRA_PARTNER_ID);
        selectedAccountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        String passedTitle = getIntent().getStringExtra(EXTRA_TITLE);
        if (passedTitle != null && !passedTitle.isEmpty()) {
            binding.tvAccountName.setText(passedTitle);
        }

        initDefaultDates();
        setupRecyclerView();
        setupListeners();
        observeViewModel();

        if ((selectedPartnerId != null && !selectedPartnerId.isEmpty())
                || (selectedAccountId != null && !selectedAccountId.isEmpty())) {
            reloadStatement();
        }
    }

    private void initDefaultDates() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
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
        binding.etFromDate.setText(sdf.format(new Date(fromDate)));
        binding.etToDate.setText(sdf.format(new Date(toDate)));
    }

    private void setupRecyclerView() {
        adapter = new StatementAdapter();
        binding.rvStatement.setLayoutManager(new LinearLayoutManager(this));
        binding.rvStatement.setAdapter(adapter);
    }

    private void setupListeners() {
        binding.cardAccountHeader.setOnClickListener(v -> showPartnerPickerDialog());
        binding.etFromDate.setOnClickListener(v -> showDatePicker(true));
        binding.etToDate.setOnClickListener(v -> showDatePicker(false));
    }

    private void observeViewModel() {
        viewModel.getAllPartners().observe(this, partners -> {
            partnersCache = partners != null ? partners : new ArrayList<>();
            if ((selectedPartnerId == null || selectedPartnerId.isEmpty())
                    && (selectedAccountId == null || selectedAccountId.isEmpty())
                    && !partnersCache.isEmpty()) {
                Partner first = partnersCache.get(0);
                selectedPartnerId = first.id;
                selectedAccountId = first.accountId;
                reloadStatement();
            }
        });

        viewModel.getStatementData().observe(this, data -> {
            if (data == null) return;
            currentData = data;
            binding.tvAccountName.setText(data.title);
            binding.tvAccountCode.setText(getString(R.string.label_code_colon) + " " + data.code
                    + (data.phone != null && !data.phone.isEmpty() ? "  |  " + data.phone : ""));

            binding.tvDebitBalance.setText(String.format(Locale.US, "%,.2f", data.totalDebit));
            binding.tvCreditBalance.setText(String.format(Locale.US, "%,.2f", data.totalCredit));
            binding.tvTotalDebit.setText(String.format(Locale.US, "%,.2f", data.totalDebit));
            binding.tvTotalCredit.setText(String.format(Locale.US, "%,.2f", data.totalCredit));
            binding.tvNetBalance.setText(String.format(Locale.US, "%,.2f", data.netBalance));

            adapter.setRows(data.rows);
            boolean empty = data.rows == null || data.rows.isEmpty();
            binding.rvStatement.setVisibility(empty ? View.GONE : View.VISIBLE);
            binding.tvEmptyStatement.setVisibility(empty ? View.VISIBLE : View.GONE);
        });
    }

    private void reloadStatement() {
        viewModel.loadStatement(selectedPartnerId, selectedAccountId, fromDate, toDate);
    }

    private void showDatePicker(boolean isFrom) {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(isFrom ? R.string.from_date : R.string.to_date))
                .setSelection(isFrom ? fromDate : toDate)
                .build();
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null) return;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(selection);
            if (isFrom) {
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                fromDate = cal.getTimeInMillis();
            } else {
                cal.set(Calendar.HOUR_OF_DAY, 23);
                cal.set(Calendar.MINUTE, 59);
                cal.set(Calendar.SECOND, 59);
                toDate = cal.getTimeInMillis();
            }
            updateDateFields();
            reloadStatement();
        });
        picker.show(getSupportFragmentManager(), isFrom ? "FROM_DATE" : "TO_DATE");
    }

    private void showPartnerPickerDialog() {
        if (partnersCache.isEmpty()) {
            Toast.makeText(this, getString(R.string.no_partners_found), Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[partnersCache.size()];
        for (int i = 0; i < partnersCache.size(); i++) {
            names[i] = partnersCache.get(i).name;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_partner_title)
                .setItems(names, (d, which) -> {
                    Partner p = partnersCache.get(which);
                    selectedPartnerId = p.id;
                    selectedAccountId = p.accountId;
                    reloadStatement();
                })
                .show();
    }

    private void shareStatementText() {
        if (currentData == null) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        String period = getString(R.string.statement_period_label, sdf.format(new Date(fromDate)), sdf.format(new Date(toDate)));
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.account_statement)).append(" - ").append(currentData.title).append("\n");
        sb.append(period).append("\n");
        sb.append("------------------------------\n");
        if (currentData.rows != null) {
            for (TransactionRow r : currentData.rows) {
                sb.append(sdf.format(new Date(r.date))).append(" | ")
                        .append(r.description != null ? r.description : "-")
                        .append("\n")
                        .append(getString(R.string.debit_short)).append(": ")
                        .append(String.format(Locale.US, "%,.2f", r.debit))
                        .append(" | ")
                        .append(getString(R.string.credit_short_label)).append(": ")
                        .append(String.format(Locale.US, "%,.2f", r.credit))
                        .append(" | ")
                        .append(getString(R.string.col_balance)).append(": ")
                        .append(String.format(Locale.US, "%,.2f", r.balance))
                        .append("\n");
            }
        }
        sb.append("------------------------------\n");
        sb.append(getString(R.string.statement_totals_label,
                String.format(Locale.US, "%,.2f", currentData.totalDebit),
                String.format(Locale.US, "%,.2f", currentData.totalCredit))).append("\n");
        sb.append(getString(R.string.statement_net_label,
                String.format(Locale.US, "%,.2f", currentData.netBalance)));

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.account_statement) + " - " + currentData.title);
        share.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(share, getString(R.string.share_statement)));
    }

    private void exportStatementPdf() {
        if (currentData == null || currentData.rows == null || currentData.rows.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        String period = getString(R.string.statement_period_label, sdf.format(new Date(fromDate)), sdf.format(new Date(toDate)));
        PdfReportManager pdfManager = new PdfReportManager(this);
        File file;
        if (PdfReportManager.isNewDesignEnabled(this)) {
            com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload sp =
                    new com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload();
            sp.accountName = currentData.title; sp.accountCode = currentData.code;
            sp.accountPhone = currentData.phone != null ? currentData.phone : "";
            sp.currencySymbol = com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.resolveCurrencySymbol(this);
            sp.totalDebit = currentData.totalDebit; sp.totalCredit = currentData.totalCredit;
            sp.currentBalance = Math.abs(currentData.netBalance); sp.isDebitBalance = currentData.netBalance >= 0;
            for (TransactionRow r : currentData.rows) {
                sp.entries.add(new com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementEntry(
                        r.date, sdf.format(new Date(r.date)), r.refNumber, r.description,
                        com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementFilter.JOURNAL,
                        r.debit, r.credit, r.balance));
            }
            file = pdfManager.createExecutiveStatementPdf(sp, fromDate, toDate, "A5".equalsIgnoreCase(com.hpp.accountantpro.utils.PrefsManager.getInstance(this).getPdfPaperSize()) ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4);
        } else {
            file = pdfManager.createStatementPdf(
                    currentData.title, currentData.code, period,
                    currentData.rows, currentData.totalDebit, currentData.totalCredit, currentData.netBalance);
        }
        if (file != null) {
            shareFile(file, "application/pdf");
        }
    }

    private void exportStatementCsv() {
        if (currentData == null || currentData.rows == null || currentData.rows.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        File file = ExportHelper.exportStatementToCSV(this, currentData.title, currentData.rows);
        if (file != null) {
            shareFile(file, "text/csv");
        }
    }

    private void shareFile(File file, String mimeType) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mimeType);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.share_statement)));
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_statement, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_share_statement) {
            shareStatementText();
            return true;
        } else if (id == R.id.action_export_statement || id == R.id.action_export_pdf || id == R.id.action_print_statement) {
            exportStatementPdf();
            return true;
        } else if (id == R.id.action_export_excel) {
            exportStatementCsv();
            return true;
        } else if (id == R.id.action_account_details) {
            showPartnerPickerDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
