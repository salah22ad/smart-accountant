package com.hpp.accountantpro.ui.sales.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import java.util.ArrayList;
import java.util.List;

public class InvoiceItemsAdapter extends RecyclerView.Adapter<InvoiceItemsAdapter.ViewHolder> {

    private List<InvoiceDetailItem> items = new ArrayList<>();
    private final OnItemActionListener listener;

    public interface OnItemActionListener {
        void onIncrease(InvoiceDetailItem item);
        void onDecrease(InvoiceDetailItem item);
        // الحذف يتم عبر السحب (Swipe) الآن
    }

    public InvoiceItemsAdapter(OnItemActionListener listener) {
        this.listener = listener;
    }

    public void setItems(List<InvoiceDetailItem> items) {
        this.items = items;
        notifyDataSetChanged();
    }

    public InvoiceDetailItem getItemAt(int position) {
        return items.get(position);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_invoice_detail, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        InvoiceDetailItem item = items.get(position);

        holder.tvName.setText(item.productName);
        holder.tvPrice.setText(String.format("%,.0f", item.price));

        // عرض الكمية بدون كسور إذا كانت صحيحة
        if(item.quantity % 1 == 0) holder.tvQty.setText(String.valueOf((int)item.quantity));
        else holder.tvQty.setText(String.valueOf(item.quantity));

        holder.tvTotal.setText(String.format("%,.0f", item.total));

        holder.btnInc.setOnClickListener(v -> listener.onIncrease(item));
        holder.btnDec.setOnClickListener(v -> listener.onDecrease(item));
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvPrice, tvQty, tvTotal;
        ImageView btnInc, btnDec;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvProductName);
            tvPrice = itemView.findViewById(R.id.tvUnitPrice);
            tvQty = itemView.findViewById(R.id.tvQuantity);
            tvTotal = itemView.findViewById(R.id.tvItemTotal);
            btnInc = itemView.findViewById(R.id.btnIncrease);
            btnDec = itemView.findViewById(R.id.btnDecrease);
        }
    }
}