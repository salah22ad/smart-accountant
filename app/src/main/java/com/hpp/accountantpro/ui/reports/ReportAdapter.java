package com.hpp.accountantpro.ui.reports;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ReportAdapter extends RecyclerView.Adapter<ReportAdapter.ViewHolder> {

    private final List<ReportItem> originalItems;
    private final List<ReportItem> filteredItems;
    private final OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(ReportItem item);
    }

    public ReportAdapter(List<ReportItem> items, OnItemClickListener listener) {
        this.originalItems = items != null ? new ArrayList<>(items) : new ArrayList<>();
        this.filteredItems = new ArrayList<>(this.originalItems);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_report_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ReportItem item = filteredItems.get(position);
        holder.title.setText(item.title != null ? item.title : "");
        holder.desc.setText(item.description != null ? item.description : "");
        holder.icon.setImageResource(item.iconRes);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(item);
        });
        if (holder.countContainer != null) holder.countContainer.setVisibility(View.GONE);
        holder.count.setVisibility(View.GONE);
        holder.updated.setVisibility(View.GONE);
    }

    @Override
    public int getItemCount() { return filteredItems.size(); }

    public void filter(String query) {
        filteredItems.clear();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            filteredItems.addAll(originalItems);
        } else {
            for (ReportItem item : originalItems) {
                String t = item.title != null ? item.title.toLowerCase(Locale.ROOT) : "";
                String d = item.description != null ? item.description.toLowerCase(Locale.ROOT) : "";
                if (t.contains(q) || d.contains(q)) {
                    filteredItems.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    public boolean isEmpty() { return filteredItems.isEmpty(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        View countContainer;
        TextView title, desc, count, updated;
        ImageView icon;
        public ViewHolder(View v) {
            super(v);
            countContainer = v.findViewById(R.id.layoutRecordCount);
            title = v.findViewById(R.id.tvReportTitle);
            desc = v.findViewById(R.id.tvReportDescription);
            icon = v.findViewById(R.id.ivReportIcon);
            count = v.findViewById(R.id.tvRecordCount);
            updated = v.findViewById(R.id.tvLastUpdated);
        }
    }
}
