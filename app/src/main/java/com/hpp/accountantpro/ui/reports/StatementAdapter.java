package com.hpp.accountantpro.ui.reports;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.data.models.TransactionRow;
import com.hpp.accountantpro.databinding.ItemStatementRowBinding;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class StatementAdapter extends RecyclerView.Adapter<StatementAdapter.ViewHolder> {

    private List<TransactionRow> rows = new ArrayList<>();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    public void setRows(List<TransactionRow> list) {
        this.rows = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    public List<TransactionRow> getRows() {
        return rows;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemStatementRowBinding binding = ItemStatementRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TransactionRow row = rows.get(position);
        holder.binding.tvTransactionDate.setText(row.date > 0 ? sdf.format(new Date(row.date)) : "-");
        holder.binding.tvDescription.setText(row.description != null && !row.description.isEmpty() ? row.description : (row.type != null ? row.type : "-"));
        holder.binding.tvReferenceNumber.setText(row.refNumber != null ? row.refNumber : "-");
        holder.binding.tvDebitAmount.setText(String.format(Locale.US, "%,.2f", row.debit));
        holder.binding.tvCreditAmount.setText(String.format(Locale.US, "%,.2f", row.credit));
        holder.binding.tvRunningBalance.setText(String.format(Locale.US, "%,.2f", row.balance));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemStatementRowBinding binding;
        ViewHolder(ItemStatementRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
