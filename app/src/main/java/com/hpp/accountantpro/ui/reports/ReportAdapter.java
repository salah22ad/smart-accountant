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

public class ReportAdapter extends RecyclerView.Adapter<ReportAdapter.ViewHolder> {

    private final List<ReportItem> originalItems; // القائمة الأصلية
    private List<ReportItem> filteredItems;       // القائمة المعروضة (بعد الفلترة)
    private final OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(ReportItem item);
    }

    public ReportAdapter(List<ReportItem> items, OnItemClickListener listener) {
        this.originalItems = new ArrayList<>(items);
        this.filteredItems = new ArrayList<>(items);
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
        holder.title.setText(item.title);
        holder.desc.setText(item.description);
        holder.icon.setImageResource(item.iconRes);
        holder.itemView.setOnClickListener(v -> listener.onItemClick(item));

        // إخفاء العدادات الثابتة في الكارد لأنها عامة
        // يمكن تفعيلها لاحقاً إذا أردنا عداد لكل تقرير
        holder.count.setVisibility(View.GONE);
        holder.updated.setVisibility(View.GONE);
    }

    @Override
    public int getItemCount() { return filteredItems.size(); }

    // دالة الفلترة (البحث)
    public void filter(String query) {
        filteredItems.clear();
        if (query.isEmpty()) {
            filteredItems.addAll(originalItems);
        } else {
            String lowerQuery = query.toLowerCase();
            for (ReportItem item : originalItems) {
                if (item.title.toLowerCase().contains(lowerQuery) ||
                        item.description.toLowerCase().contains(lowerQuery)) {
                    filteredItems.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    // للتحقق هل القائمة فارغة (لإظهار Empty View)
    public boolean isEmpty() {
        return filteredItems.isEmpty();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView title, desc, count, updated;
        ImageView icon;
        public ViewHolder(View v) {
            super(v);
            title = v.findViewById(R.id.tvReportTitle);
            desc = v.findViewById(R.id.tvReportDescription);
            icon = v.findViewById(R.id.ivReportIcon);
            count = v.findViewById(R.id.tvRecordCount);
            updated = v.findViewById(R.id.tvLastUpdated);
        }
    }
}