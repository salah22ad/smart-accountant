package com.hpp.accountantpro.ui.reports;
import com.hpp.accountantpro.utils.AppExecutors;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.JournalEntryLine;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityJournalEntriesBinding;
import com.hpp.accountantpro.databinding.ItemJournalEntryBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

public class JournalEntriesActivity extends BasicActivity {

    private ActivityJournalEntriesBinding binding;
    private AppRepository repository;
    private JournalAdapter adapter;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityJournalEntriesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = AppRepository.getInstance(getApplication());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.report_journal_entries_title), R.drawable.ic_back_arrow, null);

        adapter = new JournalAdapter(this::showEntryDetailsDialog);
        binding.rvJournalEntries.setLayoutManager(new LinearLayoutManager(this));
        binding.rvJournalEntries.setAdapter(adapter);

        repository.getAllJournalEntries().observe(this, entries -> {
            List<JournalEntry> list = entries != null ? entries : new ArrayList<>();
            adapter.setEntries(list);
            boolean empty = list.isEmpty();
            binding.rvJournalEntries.setVisibility(empty ? View.GONE : View.VISIBLE);
            binding.tvEmptyJournals.setVisibility(empty ? View.VISIBLE : View.GONE);
        });
    }

    private void showEntryDetailsDialog(JournalEntry entry) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(this);
            List<JournalEntryLine> lines = db.journalDao().getLinesByEntryIdSync(entry.id);
            List<Account> allAccounts = db.accountDao().getAllAccountsFullSync();
            Map<String, String> accNames = new HashMap<>();
            if (allAccounts != null) {
                for (Account a : allAccounts) {
                    accNames.put(a.id, a.code + " - " + a.name);
                }
            }

            StringBuilder sb = new StringBuilder();
            if (entry.description != null && !entry.description.isEmpty()) {
                sb.append(entry.description).append("\n\n");
            }
            if (lines != null) {
                for (JournalEntryLine l : lines) {
                    String acc = accNames.getOrDefault(l.accountId, l.accountId);
                    sb.append("• ").append(acc).append("\n");
                    if (l.debit > 0) {
                        sb.append("   ").append(getString(R.string.debit_short)).append(": ")
                                .append(String.format(Locale.US, "%,.2f", l.debit)).append("\n");
                    }
                    if (l.credit > 0) {
                        sb.append("   ").append(getString(R.string.credit_short_label)).append(": ")
                                .append(String.format(Locale.US, "%,.2f", l.credit)).append("\n");
                    }
                }
            }

            runOnUiThread(() -> {
                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.entry_lines_title, entry.entryNumber))
                        .setMessage(sb.toString())
                        .setPositiveButton(R.string.close, null);

                // P1-2: حجب زر العكس عن القيود المولدة آلياً + فرض صلاحية canManageJournals
                java.util.Set<String> blockedReverseTypes = new java.util.HashSet<>(java.util.Arrays.asList(
                        "SALES", "PURCHASE", "SALES_RETURN", "PURCHASE_RETURN",
                        "COGS", "COGS_RETURN", "STOCK_AUDIT", "OPENING_STOCK", "REVERSAL", "YEAR_CLOSING"));
                String refTypeForUi = entry.referenceType != null
                        ? entry.referenceType.trim().toUpperCase(java.util.Locale.US) : "";
                User rbacUser = SessionManager.getInstance(this).getCurrentUser();
                boolean canManageJournals = rbacUser != null
                        && (rbacUser.canManageJournals || rbacUser.isSuperAdmin);
                boolean canReverse = canManageJournals
                        && !"REVERSED".equals(entry.status)
                        && !"REVERSAL".equals(refTypeForUi)
                        && !blockedReverseTypes.contains(refTypeForUi);
                if (canReverse) {
                    builder.setNeutralButton(R.string.action_reverse_entry, (d, w) -> confirmReverseEntry(entry));
                }
                builder.show();
            });
        });
    }

    private void confirmReverseEntry(JournalEntry entry) {
        // P1-2: حارس صلاحية إدارة القيود
        User rbacUser = SessionManager.getInstance(this).getCurrentUser();
        if (rbacUser == null || !(rbacUser.canManageJournals || rbacUser.isSuperAdmin)) {
            Toast.makeText(this, getString(R.string.err_no_journal_permission), Toast.LENGTH_LONG).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_reverse_entry_title)
                .setMessage(getString(R.string.confirm_reverse_entry_msg, entry.entryNumber))
                .setPositiveButton(R.string.action_reverse_entry, (d, w) -> {
                    User u = SessionManager.getInstance(this).getCurrentUser();
                    repository.reverseJournalEntry(
                            entry.id,
                            u != null ? u.id : "SYSTEM",
                            u != null ? u.fullName : "System",
                            "",
                            () -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.msg_entry_reversed), Toast.LENGTH_SHORT).show()),
                            err -> runOnUiThread(() -> Toast.makeText(this, getString(R.string.err_generic, err), Toast.LENGTH_LONG).show())
                    );
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    class JournalAdapter extends RecyclerView.Adapter<JournalAdapter.VH> {
        private List<JournalEntry> items = new ArrayList<>();
        private final java.util.function.Consumer<JournalEntry> onClick;

        JournalAdapter(java.util.function.Consumer<JournalEntry> onClick) {
            this.onClick = onClick;
        }

        void setEntries(List<JournalEntry> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemJournalEntryBinding b = ItemJournalEntryBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new VH(b);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            JournalEntry e = items.get(position);
            holder.b.tvEntryNumber.setText(e.entryNumber != null ? e.entryNumber : "-");
            holder.b.tvEntryDescription.setText(e.description != null && !e.description.isEmpty() ? e.description : e.referenceType);
            holder.b.tvEntryDate.setText(sdf.format(new Date(e.entryDate)));
            holder.b.tvEntryAmount.setText(String.format(Locale.US, "%,.2f", e.totalDebit));

            boolean reversed = "REVERSED".equals(e.status);
            holder.b.tvEntryStatus.setText(reversed ? R.string.status_reversed : R.string.status_posted);
            holder.b.tvEntryStatus.setTextColor(ContextCompat.getColor(
                    JournalEntriesActivity.this, reversed ? R.color.debit_color : R.color.credit_color));

            holder.b.getRoot().setOnClickListener(v -> onClick.accept(e));
        }

        @Override
        public int getItemCount() { return items.size(); }

        class VH extends RecyclerView.ViewHolder {
            final ItemJournalEntryBinding b;
            VH(ItemJournalEntryBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
