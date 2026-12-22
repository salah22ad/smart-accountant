package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemExecStatementRowBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ExecutiveStatementAdapter extends RecyclerView.Adapter<ExecutiveStatementAdapter.Holder> {

    public interface OnFilterStatsListener {
        void onStatsChanged(int count, double sumDebit, double sumCredit, double finalBalance);
    }

    private final Context context;
    private final List<ExecutiveReportModels.StatementEntry> allEntries = new ArrayList<>();
    private final List<ExecutiveReportModels.StatementEntry> visibleEntries = new ArrayList<>();
    private final OnFilterStatsListener statsListener;
    private ExecutiveReportModels.StatementFilter activeFilter = ExecutiveReportModels.StatementFilter.ALL;
    private String searchQuery = "";

    public ExecutiveStatementAdapter(@NonNull Context context, @NonNull OnFilterStatsListener statsListener) {
        this.context = context;
        this.statsListener = statsListener;
    }

    public void setEntries(@NonNull List<ExecutiveReportModels.StatementEntry> entries) {
        allEntries.clear();
        allEntries.addAll(entries);
        applyFilters();
    }

    public void setFilter(@NonNull ExecutiveReportModels.StatementFilter filter) {
        this.activeFilter = filter;
        applyFilters();
    }

    public void setSearchQuery(@NonNull String query) {
        this.searchQuery = query.trim().toLowerCase(Locale.ROOT);
        applyFilters();
    }

    private void applyFilters() {
        visibleEntries.clear();
        double sumDr = 0.0;
        double sumCr = 0.0;
        double lastBal = 0.0;

        for (ExecutiveReportModels.StatementEntry e : allEntries) {
            boolean matchesType = activeFilter == ExecutiveReportModels.StatementFilter.ALL || e.type == activeFilter;
            boolean matchesText = searchQuery.isEmpty()
                    || (e.docNumber != null && e.docNumber.toLowerCase(Locale.ROOT).contains(searchQuery))
                    || (e.description != null && e.description.toLowerCase(Locale.ROOT).contains(searchQuery))
                    || (e.dateText != null && e.dateText.toLowerCase(Locale.ROOT).contains(searchQuery));

            if (matchesType && matchesText) {
                visibleEntries.add(e);
                sumDr += e.debit;
                sumCr += e.credit;
                lastBal = e.runningBalance;
            }
        }
        notifyDataSetChanged();
        statsListener.onStatsChanged(visibleEntries.size(), sumDr, sumCr, lastBal);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExecStatementRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ExecutiveReportModels.StatementEntry e = visibleEntries.get(position);
        ItemExecStatementRowBinding b = holder.binding;

        int bgRes = (position % 2 == 0) ? R.color.exec_rep_surface : R.color.exec_rep_surface_alt;
        b.llStmtRowRoot.setBackgroundColor(ContextCompat.getColor(context, bgRes));

        b.tvRowDate.setText(e.dateText);
        b.tvRowDocNo.setText(e.docNumber);
        b.tvRowDesc.setText(e.description);
        b.tvRowDebit.setText(e.debit > 0.005 ? ExecutiveReportModels.formatAmount(e.debit) : "-");
        b.tvRowCredit.setText(e.credit > 0.005 ? ExecutiveReportModels.formatAmount(e.credit) : "-");
        b.tvRowBalance.setText(ExecutiveReportModels.formatAmount(e.runningBalance));

        int tagBg = R.drawable.bg_exec_badge_info;
        int tagColor = R.color.exec_rep_info;
        int tagText = R.string.exec_rep_tag_journal;

        switch (e.type) {
            case INVOICE:
                tagBg = R.drawable.bg_exec_badge_info;
                tagColor = R.color.exec_rep_info;
                tagText = R.string.exec_rep_tag_invoice;
                break;
            case RECEIPT:
                tagBg = R.drawable.bg_exec_badge_positive;
                tagColor = R.color.exec_rep_positive;
                tagText = R.string.exec_rep_tag_receipt;
                break;
            case PAYMENT:
                tagBg = R.drawable.bg_exec_badge_negative;
                tagColor = R.color.exec_rep_negative;
                tagText = R.string.exec_rep_tag_payment;
                break;
            case OPENING:
                tagBg = R.drawable.bg_exec_badge_warning;
                tagColor = R.color.exec_rep_warning;
                tagText = R.string.exec_rep_tag_opening;
                break;
            case JOURNAL:
            default:
                break;
        }
        b.tvRowTag.setBackgroundResource(tagBg);
        b.tvRowTag.setTextColor(ContextCompat.getColor(context, tagColor));
        b.tvRowTag.setText(tagText);
    }

    @Override
    public int getItemCount() {
        return visibleEntries.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemExecStatementRowBinding binding;

        Holder(ItemExecStatementRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
