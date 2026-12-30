package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.JournalEntryLine;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityJournalEntriesBinding;
import com.hpp.accountantpro.databinding.ItemExecJournalLineBinding;
import com.hpp.accountantpro.databinding.ItemJournalEntryBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveDateRangeHelper;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.DatePreset;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder;
import com.hpp.accountantpro.ui.settings.PrintSettingsActivity;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.PdfReportDesign;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.ThermalPrinterManager;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class JournalEntriesActivity extends BasicActivity {

    private enum EntryFilter {
        ALL, POSTED, REVERSED, SALES, PURCHASE, VOUCHER, OPENING, MANUAL
    }

    private static final Set<String> BLOCKED_REVERSE_TYPES = new HashSet<>(Arrays.asList(
            "SALES", "PURCHASE", "SALES_RETURN", "PURCHASE_RETURN",
            "COGS", "COGS_RETURN", "STOCK_AUDIT", "OPENING_STOCK", "REVERSAL", "YEAR_CLOSING"));

    private ActivityJournalEntriesBinding binding;
    private AppRepository repository;
    private JournalAdapter adapter;

    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
    private final AtomicInteger loadGen = new AtomicInteger(0);
    private final Set<String> expandedIds = new HashSet<>();

    private List<JournalEntry> allEntries = new ArrayList<>();
    private List<JournalEntry> visibleEntries = new ArrayList<>();
    private Map<String, List<JournalEntryLine>> linesByEntryId = new HashMap<>();
    private Map<String, String> accountLabels = new HashMap<>();

    private DatePreset currentPreset = DatePreset.ALL_TIME;
    private EntryFilter activeFilter = EntryFilter.ALL;
    private long startMs = 0L;
    private long endMs = 0L;
    private String searchQuery = "";
    private String currencySymbol = "";
    private boolean canManageJournals = false;
    private boolean readOnlyShift;
    private boolean allowExport;

    public static void openShift(android.content.Context context, String shiftId, String title) {
        context.startActivity(new android.content.Intent(context,JournalEntriesActivity.class)
                .putExtra("shiftReport",true).putExtra("shiftId",shiftId).putExtra("shiftTitle",title));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityJournalEntriesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupSystemBarsAndInsets();

        repository = AppRepository.getInstance(getApplication());
        User rbacUser = SessionManager.getInstance(this).getCurrentUser();
        readOnlyShift = getIntent().getBooleanExtra("shiftReport",false);
        boolean supervisor = com.hpp.accountantpro.sync.ShiftSync.supervisor(rbacUser);
        boolean personal = com.hpp.accountantpro.utils.StaffReports.category(rbacUser) != 0;
        if (rbacUser == null || (readOnlyShift
                ? !(supervisor || (personal && rbacUser.requireShiftOpening
                    && com.hpp.accountantpro.utils.StaffReports.allowed(rbacUser)))
                : personal || !(supervisor || rbacUser.canManageJournals || rbacUser.canViewReports))) {
            finish();
            return;
        }
        canManageJournals = !readOnlyShift && (rbacUser.canManageJournals || rbacUser.isSuperAdmin);
        allowExport = rbacUser.isSuperAdmin || rbacUser.canExportReports;
        if (readOnlyShift) {
            binding.tvJournalTitle.setText(getIntent().getStringExtra("shiftTitle"));
            binding.journalPeriods.setVisibility(View.GONE);
        }
        if (!allowExport) {
            for (View button : new View[]{binding.btnTopPdf,binding.btnTopExcel,binding.btnTopPrint,
                    binding.btnTopShare,binding.bottomActionBar}) button.setVisibility(View.GONE);
        }

        long[] r = ExecutiveDateRangeHelper.computeRange(currentPreset);
        startMs = r[0];
        endMs = r[1];

        adapter = new JournalAdapter();
        binding.rvJournalEntries.setLayoutManager(new LinearLayoutManager(this));
        binding.rvJournalEntries.setAdapter(adapter);

        bindClicks();
        updateDateChipsUI();
        updateFilterChipsUI();

        AppExecutors.get().io().execute(() -> {
            String cur = ExecutiveReportsLiveBinder.resolveCurrencySymbol(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                currencySymbol = cur;
                applyFilters();
            });
        });

        var source = readOnlyShift ? AppDatabase.getDatabase(this).journalDao().observeShiftEntries(
                rbacUser.id,getIntent().getStringExtra("shiftId"),supervisor) : repository.getAllJournalEntries();
        source.observe(this, entries -> {
            allEntries = entries != null ? new ArrayList<>(entries) : new ArrayList<>();
            loadLinesAndAccounts();
        });
    }

    private void setupSystemBarsAndInsets() {
        boolean isNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            ctrl.setAppearanceLightStatusBars(!isNight);
            ctrl.setAppearanceLightNavigationBars(!isNight);
        }
        final int rl = binding.getRoot().getPaddingLeft();
        final int rt = binding.getRoot().getPaddingTop();
        final int rr = binding.getRoot().getPaddingRight();
        final int rb = binding.getRoot().getPaddingBottom();
        final int bs = binding.bottomActionBar.getPaddingStart();
        final int bt = binding.bottomActionBar.getPaddingTop();
        final int be = binding.bottomActionBar.getPaddingEnd();
        final int bb = binding.bottomActionBar.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(rl + bars.left, rt + bars.top, rr + bars.right, rb);
            binding.bottomActionBar.setPaddingRelative(bs, bt, be, bb + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());
    }

    private void bindClicks() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.chipAll.setOnClickListener(v -> applyPreset(DatePreset.ALL_TIME));
        binding.chipToday.setOnClickListener(v -> applyPreset(DatePreset.TODAY));
        binding.chipWeek.setOnClickListener(v -> applyPreset(DatePreset.THIS_WEEK));
        binding.chipMonth.setOnClickListener(v -> applyPreset(DatePreset.THIS_MONTH));
        binding.chipYear.setOnClickListener(v -> applyPreset(DatePreset.THIS_YEAR));
        binding.btnDateRange.setOnClickListener(v -> openCustomDatePicker());

        binding.chipFilterAll.setOnClickListener(v -> selectFilter(EntryFilter.ALL));
        binding.chipFilterPosted.setOnClickListener(v -> selectFilter(EntryFilter.POSTED));
        binding.chipFilterReversed.setOnClickListener(v -> selectFilter(EntryFilter.REVERSED));
        binding.chipFilterSales.setOnClickListener(v -> selectFilter(EntryFilter.SALES));
        binding.chipFilterPurchase.setOnClickListener(v -> selectFilter(EntryFilter.PURCHASE));
        binding.chipFilterVouchers.setOnClickListener(v -> selectFilter(EntryFilter.VOUCHER));
        binding.chipFilterOpening.setOnClickListener(v -> selectFilter(EntryFilter.OPENING));
        binding.chipFilterManual.setOnClickListener(v -> selectFilter(EntryFilter.MANUAL));

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        View.OnClickListener shareClick = v -> showShareChooser();
        View.OnClickListener printClick = v -> printThermalSummary();
        View.OnClickListener excelClick = v -> exportCsv();
        View.OnClickListener pdfClick = v -> exportPdfWithPaperPicker();

        binding.btnTopShare.setOnClickListener(shareClick);
        binding.btnBottomShare.setOnClickListener(shareClick);
        binding.btnTopPrint.setOnClickListener(printClick);
        binding.btnBottomPrint.setOnClickListener(printClick);
        binding.btnTopExcel.setOnClickListener(excelClick);
        binding.btnBottomExcel.setOnClickListener(excelClick);
        binding.btnTopPdf.setOnClickListener(pdfClick);
        binding.btnBottomPdf.setOnClickListener(pdfClick);
    }

    private void loadLinesAndAccounts() {
        final int token = loadGen.incrementAndGet();
        Set<String> scopedIds = new HashSet<>();
        if (readOnlyShift) for (JournalEntry entry : allEntries) scopedIds.add(entry.id);
        binding.progressBar.setVisibility(View.VISIBLE);
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(getApplicationContext());
            List<Account> accs = db.accountDao().getAllAccountsFullSync();
            Map<String, String> accMap = new HashMap<>();
            if (accs != null) {
                for (Account a : accs) {
                    if (a == null || a.id == null) continue;
                    String code = a.code != null ? a.code.trim() : "";
                    String name = a.name != null ? a.name.trim() : "";
                    accMap.put(a.id, code.isEmpty() ? name : (code + " - " + name));
                }
            }
            List<JournalEntryLine> allLines = db.journalDao().getAllLinesSync();
            Map<String, List<JournalEntryLine>> grouped = new HashMap<>();
            if (allLines != null) {
                for (JournalEntryLine l : allLines) {
                    if (l == null || l.journalEntryId == null || (readOnlyShift && !scopedIds.contains(l.journalEntryId))) continue;
                    List<JournalEntryLine> list = grouped.get(l.journalEntryId);
                    if (list == null) {
                        list = new ArrayList<>();
                        grouped.put(l.journalEntryId, list);
                    }
                    list.add(l);
                }
            }
            String cur = currencySymbol.isEmpty()
                    ? ExecutiveReportsLiveBinder.resolveCurrencySymbol(getApplicationContext())
                    : currencySymbol;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != loadGen.get()) return;
                binding.progressBar.setVisibility(View.GONE);
                accountLabels = accMap;
                linesByEntryId = grouped;
                currencySymbol = cur;
                applyFilters();
            });
        });
    }

    private void applyPreset(@NonNull DatePreset preset) {
        currentPreset = preset;
        long[] r = ExecutiveDateRangeHelper.computeRange(preset);
        startMs = r[0];
        endMs = r[1];
        updateDateChipsUI();
        applyFilters();
    }

    private void selectFilter(@NonNull EntryFilter filter) {
        activeFilter = filter;
        updateFilterChipsUI();
        applyFilters();
    }

    private void openCustomDatePicker() {
        long initStart = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(
                startMs > 0L ? startMs : System.currentTimeMillis());
        long initEnd = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(
                endMs > 0L ? endMs : System.currentTimeMillis());
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.exec_rep_select_range)
                .setSelection(new Pair<>(initStart, initEnd))
                .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && sel.first != null && sel.second != null) {
                startMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.first, false);
                endMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.second, true);
                currentPreset = DatePreset.CUSTOM;
                updateDateChipsUI();
                applyFilters();
            }
        });
        picker.show(getSupportFragmentManager(), "exec_journal_range");
    }

    private void updateDateChipsUI() {
        styleChip(binding.chipAll, currentPreset == DatePreset.ALL_TIME);
        styleChip(binding.chipToday, currentPreset == DatePreset.TODAY);
        styleChip(binding.chipWeek, currentPreset == DatePreset.THIS_WEEK);
        styleChip(binding.chipMonth, currentPreset == DatePreset.THIS_MONTH);
        styleChip(binding.chipYear, currentPreset == DatePreset.THIS_YEAR);
        binding.tvDateRange.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
    }

    private void updateFilterChipsUI() {
        styleChip(binding.chipFilterAll, activeFilter == EntryFilter.ALL);
        styleChip(binding.chipFilterPosted, activeFilter == EntryFilter.POSTED);
        styleChip(binding.chipFilterReversed, activeFilter == EntryFilter.REVERSED);
        styleChip(binding.chipFilterSales, activeFilter == EntryFilter.SALES);
        styleChip(binding.chipFilterPurchase, activeFilter == EntryFilter.PURCHASE);
        styleChip(binding.chipFilterVouchers, activeFilter == EntryFilter.VOUCHER);
        styleChip(binding.chipFilterOpening, activeFilter == EntryFilter.OPENING);
        styleChip(binding.chipFilterManual, activeFilter == EntryFilter.MANUAL);
    }

    private void styleChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_exec_chip_active : R.drawable.bg_exec_chip_inactive);
        tv.setTextColor(ContextCompat.getColor(this,
                active ? R.color.exec_rep_on_primary : R.color.exec_rep_text_primary));
    }

    private void applyFilters() {
        List<JournalEntry> out = new ArrayList<>();
        double sumDr = 0.0;
        double sumCr = 0.0;
        int reversedCount = 0;

        for (JournalEntry e : allEntries) {
            if (e == null) continue;
            if (startMs > 0L && e.entryDate < startMs) continue;
            if (endMs > 0L && e.entryDate > endMs) continue;
            if (!matchesEntryFilter(e)) continue;
            if (!matchesSearch(e)) continue;

            out.add(e);
            sumDr += e.totalDebit;
            sumCr += e.totalCredit;
            if ("REVERSED".equals(e.status)) reversedCount++;
        }

        visibleEntries = out;
        adapter.notifyDataSetChanged();

        boolean empty = out.isEmpty();
        binding.rvJournalEntries.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.tvEmptyJournals.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.tvEmptyJournals.setText(allEntries.isEmpty()
                ? R.string.no_journal_entries : R.string.exec_jrn_empty_filtered);

        updateSubtitleAndKpis(out.size(), sumDr, sumCr, reversedCount);
    }

    private void updateSubtitleAndKpis(int count, double sumDr, double sumCr, int reversedCount) {
        String cur = currencySymbol != null ? currencySymbol : "";
        String rangeText = ExecutiveDateRangeHelper.formatRange(startMs, endMs);
        binding.tvJournalSubtitle.setText(getString(
                startMs <= 0L ? R.string.exec_jrn_subtitle_all_count : R.string.exec_jrn_subtitle_count,
                rangeText, count, cur));

        if (readOnlyShift) binding.tvJournalSubtitle.setText(getString(R.string.shift_read_only,count));
        binding.tvKpiDebit.setText(ExecutiveReportModels.formatCurrency(sumDr, cur));
        binding.tvKpiCredit.setText(ExecutiveReportModels.formatCurrency(sumCr, cur));
        binding.tvKpiCount.setText(String.format(Locale.US, "%d", count));
        binding.tvKpiReversed.setText(String.format(Locale.US, "%d", reversedCount));

        double diff = Math.abs(sumDr - sumCr);
        boolean balanced = diff < 0.01;
        binding.tvKpiBalanceBadge.setText(balanced
                ? getString(R.string.exec_rep_trial_balanced)
                : getString(R.string.exec_rep_trial_unbalanced, ExecutiveReportModels.formatAmount(diff)));
        binding.tvKpiBalanceBadge.setBackgroundResource(balanced
                ? R.drawable.bg_exec_badge_positive : R.drawable.bg_exec_badge_negative);
        binding.tvKpiBalanceBadge.setTextColor(ContextCompat.getColor(this,
                balanced ? R.color.exec_rep_positive : R.color.exec_rep_negative));
    }

    private boolean matchesEntryFilter(@NonNull JournalEntry e) {
        if (activeFilter == EntryFilter.ALL) return true;
        String status = e.status != null ? e.status.trim().toUpperCase(Locale.US) : "";
        String rt = e.referenceType != null ? e.referenceType.trim().toUpperCase(Locale.US) : "";
        switch (activeFilter) {
            case POSTED:
                return !"REVERSED".equals(status);
            case REVERSED:
                return "REVERSED".equals(status);
            case SALES:
                return "SALES".equals(rt) || "SALES_RETURN".equals(rt)
                        || "COGS".equals(rt) || "COGS_RETURN".equals(rt);
            case PURCHASE:
                return "PURCHASE".equals(rt) || "PURCHASE_RETURN".equals(rt);
            case VOUCHER:
                return "RECEIPT".equals(rt) || "PAYMENT".equals(rt)
                        || "EXPENSE".equals(rt) || "TRANSFER".equals(rt) || "BOX_TRANSFER".equals(rt);
            case OPENING:
                return isOpening(rt);
            case MANUAL:
                return !(isOpening(rt) || "SALES".equals(rt) || "SALES_RETURN".equals(rt)
                        || "COGS".equals(rt) || "COGS_RETURN".equals(rt)
                        || "PURCHASE".equals(rt) || "PURCHASE_RETURN".equals(rt)
                        || "RECEIPT".equals(rt) || "PAYMENT".equals(rt)
                        || "EXPENSE".equals(rt) || "TRANSFER".equals(rt) || "BOX_TRANSFER".equals(rt));
            default:
                return true;
        }
    }

    private boolean matchesSearch(@NonNull JournalEntry e) {
        if (searchQuery.isEmpty()) return true;
        if (containsIgnoreCase(e.entryNumber, searchQuery)) return true;
        if (containsIgnoreCase(e.description, searchQuery)) return true;
        if (containsIgnoreCase(e.referenceType, searchQuery)) return true;
        String dt = sdf.format(new Date(e.entryDate));
        if (dt.toLowerCase(Locale.ROOT).contains(searchQuery)) return true;
        List<JournalEntryLine> lines = linesByEntryId.get(e.id);
        if (lines != null) {
            for (JournalEntryLine l : lines) {
                if (l == null) continue;
                String accLabel = accountLabels.getOrDefault(l.accountId, "");
                if (containsIgnoreCase(accLabel, searchQuery)) return true;
                if (containsIgnoreCase(l.description, searchQuery)) return true;
            }
        }
        return false;
    }

    private boolean containsIgnoreCase(@Nullable String text, @NonNull String needleLower) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private boolean canReverseEntry(@NonNull JournalEntry entry) {
        String refType = entry.referenceType != null
                ? entry.referenceType.trim().toUpperCase(Locale.US) : "";
        return canManageJournals
                && !"REVERSED".equals(entry.status)
                && !"REVERSAL".equals(refType)
                && !BLOCKED_REVERSE_TYPES.contains(refType);
    }

    private void confirmReverseEntry(@NonNull JournalEntry entry) {
        if (!canManageJournals) {
            Toast.makeText(this, getString(R.string.err_no_journal_permission), Toast.LENGTH_LONG).show();
            return;
        }
        ConfirmActionBottomSheet sheet = ConfirmActionBottomSheet.newInstance(
                getString(R.string.confirm_reverse_entry_title),
                getString(R.string.confirm_reverse_entry_msg, entry.entryNumber != null ? entry.entryNumber : "-"),
                getString(R.string.action_reverse_entry),
                R.drawable.ic_warning,
                true
        );
        sheet.setOnConfirmListener(() -> {
            User u = SessionManager.getInstance(this).getCurrentUser();
            repository.reverseJournalEntry(
                    entry.id,
                    u != null ? u.id : "SYSTEM",
                    u != null ? u.fullName : "System",
                    "",
                    () -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.msg_entry_reversed), Toast.LENGTH_SHORT).show()),
                    err -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.err_generic, err), Toast.LENGTH_LONG).show())
            );
        });
        sheet.show(getSupportFragmentManager(), "sheet_confirm_reverse_je");
    }

    private static boolean isOpening(String type) {
        return "OPENING".equals(type) || "OPENING_STOCK".equals(type) || "STOCK_OPENING".equals(type);
    }

    private void resolveTypeTag(@Nullable String rawType, TextView tv) {
        String rt = rawType != null ? rawType.trim().toUpperCase(Locale.US) : "";
        int labelRes = R.string.exec_jrn_tag_manual;
        int bgRes = R.drawable.bg_exec_badge_info;
        int colorRes = R.color.exec_rep_info;

        if (isOpening(rt)) {
            labelRes = R.string.ops_opening;
        } else if ("SALES".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_sales;
            bgRes = R.drawable.bg_exec_badge_positive;
            colorRes = R.color.exec_rep_positive;
        } else if ("PURCHASE".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_purchase;
            bgRes = R.drawable.bg_exec_badge_warning;
            colorRes = R.color.exec_rep_warning;
        } else if ("SALES_RETURN".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_sales_return;
            bgRes = R.drawable.bg_exec_badge_negative;
            colorRes = R.color.exec_rep_negative;
        } else if ("PURCHASE_RETURN".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_purchase_return;
            bgRes = R.drawable.bg_exec_badge_warning;
            colorRes = R.color.exec_rep_warning;
        } else if ("COGS".equals(rt) || "COGS_RETURN".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_cogs;
            bgRes = R.drawable.bg_exec_badge_info;
            colorRes = R.color.exec_rep_info;
        } else if ("RECEIPT".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_receipt;
            bgRes = R.drawable.bg_exec_badge_positive;
            colorRes = R.color.exec_rep_positive;
        } else if ("PAYMENT".equals(rt) || "EXPENSE".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_payment;
            bgRes = R.drawable.bg_exec_badge_negative;
            colorRes = R.color.exec_rep_negative;
        } else if ("OPENING".equals(rt) || "OPENING_STOCK".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_opening;
            bgRes = R.drawable.bg_exec_badge_warning;
            colorRes = R.color.exec_rep_warning;
        } else if ("ADJUSTMENT".equals(rt) || "STOCK_AUDIT".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_adjustment;
            bgRes = R.drawable.bg_exec_badge_warning;
            colorRes = R.color.exec_rep_warning;
        } else if ("REVERSAL".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_reversal;
            bgRes = R.drawable.bg_exec_badge_negative;
            colorRes = R.color.exec_rep_negative;
        } else if ("YEAR_CLOSING".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_closing;
            bgRes = R.drawable.bg_exec_badge_info;
            colorRes = R.color.exec_rep_info;
        } else if ("TRANSFER".equals(rt) || "BOX_TRANSFER".equals(rt)) {
            labelRes = R.string.exec_jrn_tag_transfer;
            bgRes = R.drawable.bg_exec_badge_info;
            colorRes = R.color.exec_rep_info;
        }

        tv.setText(labelRes);
        tv.setBackgroundResource(bgRes);
        tv.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    private String buildSingleEntryText(@NonNull JournalEntry entry) {
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.entry_lines_title, entry.entryNumber != null ? entry.entryNumber : "-")).append("\n");
        sb.append(sdf.format(new Date(entry.entryDate))).append("\n");
        if (entry.description != null && !entry.description.trim().isEmpty()) {
            sb.append(entry.description.trim()).append("\n");
        }
        sb.append("--------------------------------\n");
        List<JournalEntryLine> lines = linesByEntryId.get(entry.id);
        if (lines != null) {
            for (JournalEntryLine l : lines) {
                if (l == null) continue;
                String acc = accountLabels.getOrDefault(l.accountId, l.accountId);
                sb.append("• ").append(acc).append("\n");
                if (l.debit > 0.005) {
                    sb.append("  ").append(getString(R.string.exec_rep_col_debit)).append(": ")
                            .append(ExecutiveReportModels.formatCurrency(l.debit, currencySymbol)).append("\n");
                }
                if (l.credit > 0.005) {
                    sb.append("  ").append(getString(R.string.exec_rep_col_credit)).append(": ")
                            .append(ExecutiveReportModels.formatCurrency(l.credit, currencySymbol)).append("\n");
                }
                if (l.foreignAmount > 0.005 && Math.abs(l.exchangeRate - 1.0) > 0.0001) {
                    sb.append("  ").append(getString(R.string.pdf2_jrn_fx_prefix)).append(" ")
                            .append(ExecutiveReportModels.formatAmount(l.foreignAmount))
                            .append(" @ ")
                            .append(ExecutiveReportModels.formatAmount(l.exchangeRate)).append("\n");
                }
            }
        }
        sb.append("--------------------------------\n");
        sb.append(getString(R.string.exec_rep_total_line)).append(": ")
                .append(getString(R.string.exec_rep_col_debit)).append(" ")
                .append(ExecutiveReportModels.formatAmount(entry.totalDebit))
                .append(" | ")
                .append(getString(R.string.exec_rep_col_credit)).append(" ")
                .append(ExecutiveReportModels.formatAmount(entry.totalCredit));
        return sb.toString();
    }

    private String buildSummaryText() {
        String title = getString(R.string.report_journal_entries_title);
        StringBuilder sb = new StringBuilder();
        sb.append(title).append("\n");
        sb.append(ExecutiveDateRangeHelper.formatRange(startMs, endMs)).append("\n");
        sb.append("--------------------------------\n");
        int limit = Math.min(visibleEntries.size(), 50);
        double sumDr = 0.0, sumCr = 0.0;
        for (int i = 0; i < limit; i++) {
            JournalEntry e = visibleEntries.get(i);
            sumDr += e.totalDebit;
            sumCr += e.totalCredit;
            sb.append(e.entryNumber != null ? e.entryNumber : "-")
                    .append(" | ").append(sdf.format(new Date(e.entryDate))).append("\n");
            if (e.description != null && !e.description.trim().isEmpty()) {
                sb.append("  ").append(e.description.trim()).append("\n");
            }
            sb.append("  ").append(getString(R.string.exec_rep_col_debit)).append(": ")
                    .append(ExecutiveReportModels.formatAmount(e.totalDebit))
                    .append(" | ").append(getString(R.string.exec_rep_col_credit)).append(": ")
                    .append(ExecutiveReportModels.formatAmount(e.totalCredit)).append("\n");
        }
        sb.append("--------------------------------\n");
        sb.append(getString(R.string.exec_rep_total_line)).append(": ")
                .append(ExecutiveReportModels.formatAmount(sumDr))
                .append(" / ").append(ExecutiveReportModels.formatAmount(sumCr));
        return sb.toString();
    }

    private void showShareChooser() {
        if (visibleEntries.isEmpty()) {
            Toast.makeText(this, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] opts = {
                getString(R.string.exec_rep_share_text),
                getString(R.string.exec_rep_share_pdf),
                getString(R.string.exec_rep_share_csv)
        };
        new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.exec_rep_share_choose)
                .setItems(opts, (d, which) -> {
                    if (which == 0) shareText(getString(R.string.report_journal_entries_title), buildSummaryText());
                    else if (which == 1) exportPdfWithPaperPicker();
                    else exportCsv();
                }).show();
    }

    private void shareText(@NonNull String subject, @NonNull String body) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, subject);
        send.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(send, getString(R.string.exec_rep_share)));
    }

    private void printThermalSummary() {
        if (visibleEntries.isEmpty()) {
            Toast.makeText(this, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
            return;
        }
        ThermalPrinterManager printer = new ThermalPrinterManager(getApplicationContext());
        if (!printer.isThermalConfigured()) {
            Toast.makeText(this, R.string.exec_rep_printer_not_configured, Toast.LENGTH_LONG).show();
            try {
                Intent i = new Intent(this, PrintSettingsActivity.class);
                startActivity(i);
            } catch (Exception ignored) {}
            return;
        }
        printer.printPlainText(getString(R.string.report_journal_entries_title), buildSummaryText(),
                new ThermalPrinterManager.PrintCallback() {
                    @Override
                    public void onSuccess(String message) {
                        runOnUiThread(() -> Toast.makeText(JournalEntriesActivity.this,
                                R.string.exec_rep_print_success, Toast.LENGTH_SHORT).show());
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> Toast.makeText(JournalEntriesActivity.this,
                                getString(R.string.exec_rep_print_failed, error != null ? error : ""),
                                Toast.LENGTH_LONG).show());
                    }
                });
    }

    private void exportPdfWithPaperPicker() {
        if (visibleEntries.isEmpty()) {
            Toast.makeText(this, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final String title = getString(R.string.report_journal_entries_title);
        final String[] headers = {
                getString(R.string.exec_jrn_col_entry_desc),
                getString(R.string.exec_rep_col_debit),
                getString(R.string.exec_rep_col_credit)
        };
        final List<ReportsDao.ReportRow> rows = new ArrayList<>();
        double sumDr = 0.0, sumCr = 0.0;
        for (JournalEntry e : visibleEntries) {
            ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
            String desc = (e.description != null && !e.description.trim().isEmpty())
                    ? e.description.trim() : (e.referenceType != null ? e.referenceType : "-");
            rr.name = (e.entryNumber != null ? e.entryNumber : "-") + " | "
                    + sdf.format(new Date(e.entryDate)) + " | " + desc;
            rr.count = e.totalDebit;
            rr.total = e.totalCredit;
            rows.add(rr);
            sumDr += e.totalDebit;
            sumCr += e.totalCredit;
        }
        ReportsDao.ReportRow totalRow = new ReportsDao.ReportRow();
        totalRow.name = getString(R.string.exec_rep_total_line);
        totalRow.count = sumDr;
        totalRow.total = sumCr;
        rows.add(totalRow);

        PdfReportManager.PaperSize size = "A5".equalsIgnoreCase(com.hpp.accountantpro.utils.PrefsManager.getInstance(this).getPdfPaperSize())
                ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4;
        AppExecutors.get().io().execute(() -> {
                        File pdf = PdfReportManager.isNewDesignEnabled(getApplicationContext())
                                ? PdfReportDesign.renderJournal(getApplicationContext(), visibleEntries, linesByEntryId, accountLabels, startMs, endMs, size)
                                : new PdfReportManager(getApplicationContext()).createReportPdfFile(title, headers, rows, size);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (pdf == null || !pdf.exists()) {
                                Toast.makeText(this, getString(R.string.exec_rep_export_failed, "PDF"), Toast.LENGTH_SHORT).show();
                                return;
                            }
                            openOrShareFile(pdf, "application/pdf", Intent.ACTION_VIEW);
                        });
                    });
    }

    private void exportCsv() {
        if (visibleEntries.isEmpty()) {
            Toast.makeText(this, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<JournalEntry> snapshot = new ArrayList<>(visibleEntries);
        final Map<String, List<JournalEntryLine>> linesSnap = new HashMap<>(linesByEntryId);
        final Map<String, String> accSnap = new HashMap<>(accountLabels);
        AppExecutors.get().io().execute(() -> {
            try {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir == null) dir = getCacheDir();
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, "journal_entries_" + ExecutiveDateRangeHelper.formatDate(System.currentTimeMillis()) + ".csv");
                try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
                    bw.write('\ufeff');
                    bw.write("EntryNo,Date,Type,Status,Description,Account,Debit,Credit");
                    bw.newLine();
                    for (JournalEntry e : snapshot) {
                        List<JournalEntryLine> ls = linesSnap.get(e.id);
                        String dt = sdf.format(new Date(e.entryDate));
                        if (ls == null || ls.isEmpty()) {
                            bw.write(csvCell(e.entryNumber) + "," + csvCell(dt) + "," + csvCell(e.referenceType) + ","
                                    + csvCell(e.status) + "," + csvCell(e.description) + ",\"\","
                                    + e.totalDebit + "," + e.totalCredit);
                            bw.newLine();
                        } else {
                            for (JournalEntryLine l : ls) {
                                String acc = accSnap.getOrDefault(l.accountId, l.accountId);
                                String lineDesc = (l.description != null && !l.description.trim().isEmpty())
                                        ? l.description : e.description;
                                bw.write(csvCell(e.entryNumber) + "," + csvCell(dt) + "," + csvCell(e.referenceType) + ","
                                        + csvCell(e.status) + "," + csvCell(lineDesc) + "," + csvCell(acc) + ","
                                        + l.debit + "," + l.credit);
                                bw.newLine();
                            }
                        }
                    }
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, R.string.exec_rep_export_csv_ready, Toast.LENGTH_SHORT).show();
                    openOrShareFile(file, "text/csv", Intent.ACTION_SEND);
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, getString(R.string.exec_rep_export_failed, ex.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void openOrShareFile(@NonNull File file, @NonNull String mime, @NonNull String action) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent intent = new Intent(action);
            if (Intent.ACTION_SEND.equals(action)) {
                intent.setType(mime);
                intent.putExtra(Intent.EXTRA_STREAM, uri);
            } else {
                intent.setDataAndType(uri, mime);
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.title_open_report)));
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.exec_rep_export_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private String csvCell(@Nullable String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private class JournalAdapter extends RecyclerView.Adapter<JournalAdapter.VH> {

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(ItemJournalEntryBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            JournalEntry e = visibleEntries.get(position);
            ItemJournalEntryBinding b = holder.b;

            b.tvEntryNumber.setText(e.entryNumber != null ? e.entryNumber : "-");
            b.tvEntryDescription.setText(
                    e.description != null && !e.description.trim().isEmpty()
                            ? e.description.trim()
                            : (e.referenceType != null ? e.referenceType : "-"));
            b.tvEntryDate.setText(sdf.format(new Date(e.entryDate)));
            b.tvEntryAmount.setText(ExecutiveReportModels.formatCurrency(e.totalDebit, currencySymbol));

            resolveTypeTag(e.referenceType, b.tvEntryTypeTag);

            boolean reversed = "REVERSED".equals(e.status);
            b.tvEntryStatus.setText(reversed ? R.string.status_reversed : R.string.status_posted);
            b.tvEntryStatus.setBackgroundResource(reversed
                    ? R.drawable.bg_exec_badge_negative : R.drawable.bg_exec_badge_positive);
            b.tvEntryStatus.setTextColor(ContextCompat.getColor(JournalEntriesActivity.this,
                    reversed ? R.color.exec_rep_negative : R.color.exec_rep_positive));

            List<JournalEntryLine> lines = linesByEntryId.get(e.id);
            int lineCount = lines != null ? lines.size() : 0;
            String linesText = getString(R.string.exec_jrn_lines_count, lineCount);
            boolean hasFx = false;
            if (lines != null) {
                for (JournalEntryLine fxL : lines) {
                    if (fxL != null && fxL.foreignAmount > 0.005 && Math.abs(fxL.exchangeRate - 1.0) > 0.0001) {
                        hasFx = true;
                        break;
                    }
                }
            }
            if (hasFx) {
                linesText = linesText + " · " + getString(R.string.pdf2_jrn_fx_prefix).replace(":", "").trim();
            }
            b.tvEntryLinesCount.setText(linesText);

            boolean expanded = readOnlyShift != expandedIds.contains(e.id);
            bindExpandedState(b, e, lines, expanded);

            b.llEntryHeader.setOnClickListener(v -> {
                boolean nowExpanded = readOnlyShift == expandedIds.contains(e.id);
                if (nowExpanded != readOnlyShift) expandedIds.add(e.id);
                else expandedIds.remove(e.id);
                bindExpandedState(b, e, linesByEntryId.get(e.id), nowExpanded);
                b.ivChevron.animate().rotation(nowExpanded ? 0f : -180f).setDuration(160).start();
            });

            b.btnShareEntry.setVisibility(allowExport ? View.VISIBLE : View.GONE);
            b.btnShareEntry.setOnClickListener(v ->
                    shareText(getString(R.string.entry_lines_title, e.entryNumber != null ? e.entryNumber : "-"),
                            buildSingleEntryText(e)));

            boolean allowRev = canReverseEntry(e);
            b.btnReverseEntry.setVisibility(allowRev ? View.VISIBLE : View.GONE);
            if (allowRev) {
                b.btnReverseEntry.setOnClickListener(v -> confirmReverseEntry(e));
            }
        }

        private void bindExpandedState(ItemJournalEntryBinding b, JournalEntry entry,
                                       @Nullable List<JournalEntryLine> lines, boolean expanded) {
            b.llEntryBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
            b.llEntryHeader.setBackgroundResource(expanded
                    ? R.drawable.bg_exec_group_header : R.drawable.bg_exec_group_header_closed);
            b.ivChevron.setRotation(expanded ? 0f : -180f);
            if (!expanded) return;

            b.llLinesContainer.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(JournalEntriesActivity.this);
            double drSum = 0.0, crSum = 0.0;

            if (lines == null || lines.isEmpty()) {
                TextView emptyTv = new TextView(JournalEntriesActivity.this);
                int pad = Math.round(12 * getResources().getDisplayMetrics().density);
                emptyTv.setPadding(pad, pad, pad, pad);
                emptyTv.setText(R.string.exec_jrn_no_lines);
                emptyTv.setTextSize(11.5f);
                emptyTv.setTextColor(ContextCompat.getColor(JournalEntriesActivity.this, R.color.exec_rep_text_hint));
                b.llLinesContainer.addView(emptyTv);
            } else {
                String entryDesc = entry.description != null ? entry.description.trim() : "";
                int drColor = ContextCompat.getColor(JournalEntriesActivity.this, R.color.exec_rep_info);
                int crColor = ContextCompat.getColor(JournalEntriesActivity.this, R.color.exec_rep_warning);
                int mutedColor = ContextCompat.getColor(JournalEntriesActivity.this, R.color.exec_rep_text_hint);

                for (int i = 0; i < lines.size(); i++) {
                    JournalEntryLine l = lines.get(i);
                    ItemExecJournalLineBinding lb = ItemExecJournalLineBinding.inflate(
                            inflater, b.llLinesContainer, false);
                    lb.tvLineAccount.setText(accountLabels.getOrDefault(l.accountId, l.accountId));

                    String lDesc = l.description != null ? l.description.trim() : "";
                    String fxLine = "";
                    if (l.foreignAmount > 0.005 && Math.abs(l.exchangeRate - 1.0) > 0.0001) {
                        fxLine = getString(R.string.pdf2_jrn_fx_prefix) + " "
                                + ExecutiveReportModels.formatAmount(l.foreignAmount)
                                + " @ "
                                + ExecutiveReportModels.formatAmount(l.exchangeRate);
                    }
                    String shownDesc = (!lDesc.isEmpty() && !lDesc.equals(entryDesc)) ? lDesc : "";
                    if (!fxLine.isEmpty()) {
                        shownDesc = shownDesc.isEmpty() ? fxLine : (shownDesc + " · " + fxLine);
                    }
                    if (!shownDesc.isEmpty()) {
                        lb.tvLineDesc.setText(shownDesc);
                        lb.tvLineDesc.setVisibility(View.VISIBLE);
                    } else {
                        lb.tvLineDesc.setVisibility(View.GONE);
                    }

                    if (l.debit > 0.005) {
                        lb.tvLineDebit.setText(ExecutiveReportModels.formatAmount(l.debit));
                        lb.tvLineDebit.setTextColor(drColor);
                    } else {
                        lb.tvLineDebit.setText("-");
                        lb.tvLineDebit.setTextColor(mutedColor);
                    }

                    if (l.credit > 0.005) {
                        lb.tvLineCredit.setText(ExecutiveReportModels.formatAmount(l.credit));
                        lb.tvLineCredit.setTextColor(crColor);
                    } else {
                        lb.tvLineCredit.setText("-");
                        lb.tvLineCredit.setTextColor(mutedColor);
                    }

                    lb.viewLineDivider.setVisibility(i == lines.size() - 1 ? View.GONE : View.VISIBLE);
                    b.llLinesContainer.addView(lb.getRoot());
                    drSum += l.debit;
                    crSum += l.credit;
                }
            }

            b.tvSubtotalDebit.setText(ExecutiveReportModels.formatAmount(drSum));
            b.tvSubtotalCredit.setText(ExecutiveReportModels.formatAmount(crSum));
        }

        @Override
        public int getItemCount() {
            return visibleEntries.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final ItemJournalEntryBinding b;
            VH(ItemJournalEntryBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
