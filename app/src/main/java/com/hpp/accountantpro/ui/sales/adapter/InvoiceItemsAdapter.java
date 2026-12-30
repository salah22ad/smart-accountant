package com.hpp.accountantpro.ui.sales.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class InvoiceItemsAdapter extends RecyclerView.Adapter<InvoiceItemsAdapter.ViewHolder> {

    private List<InvoiceDetailItem> items = new ArrayList<>();
    private Map<String, List<ProductUnit>> unitsMap = new HashMap<>();
    private final OnItemActionListener listener;

    public interface OnItemActionListener {
        void onIncrease(InvoiceDetailItem item);
        void onDecrease(InvoiceDetailItem item);
        default void onUnitClick(InvoiceDetailItem item) {}
    }

    public InvoiceItemsAdapter(OnItemActionListener listener) {
        this.listener = listener;
    }

    public void setItems(List<InvoiceDetailItem> items) {
        this.items = items != null ? items : new ArrayList<>();
        notifyDataSetChanged();
    }

    public void setUnitsMap(Map<String, List<ProductUnit>> map) {
        this.unitsMap = map != null ? map : new HashMap<>();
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

        holder.tvName.setText(item.productName != null ? item.productName : "-");
        boolean dated=item.lotExpiry!=null && !item.lotExpiry.isEmpty();
        holder.tvExpiry.setVisibility(dated ? View.VISIBLE : View.GONE);
        holder.tvExpiry.setText(dated ? holder.itemView.getContext().getString(R.string.expiry_date)
                +" · \u2066"+item.lotExpiry+"\u2069" : "");
        holder.tvPrice.setText(String.format(Locale.US, "%,.2f", item.price));
        holder.tvQty.setText(UnitConversionHelper.formatQty(item.quantity));
        holder.tvTotal.setText(String.format(Locale.US, "%,.2f", item.total));

        List<ProductUnit> extras = unitsMap.get(item.productId);
        boolean hasMultiUnits = extras != null && !extras.isEmpty();
        String uName = (item.unitName != null && !item.unitName.trim().isEmpty())
                ? item.unitName.trim()
                : holder.itemView.getContext().getString(R.string.piece);

        if (holder.tvUnitBadge != null) {
            holder.tvUnitBadge.setVisibility(View.VISIBLE);
            holder.tvUnitBadge.setText(hasMultiUnits ? (uName + " ▾") : uName);
            holder.tvUnitBadge.setOnClickListener(v -> {
                if (hasMultiUnits && listener != null) {
                    listener.onUnitClick(item);
                }
            });
        }

        holder.btnInc.setOnClickListener(v -> { if (listener != null) listener.onIncrease(item); });
        holder.btnDec.setOnClickListener(v -> { if (listener != null) listener.onDecrease(item); });
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvExpiry, tvPrice, tvQty, tvTotal, tvUnitBadge;
        ImageView btnInc, btnDec;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvExpiry = itemView.findViewById(R.id.tvReceiptExpiry);
            tvName = itemView.findViewById(R.id.tvProductName);
            tvPrice = itemView.findViewById(R.id.tvUnitPrice);
            tvQty = itemView.findViewById(R.id.tvQuantity);
            tvTotal = itemView.findViewById(R.id.tvItemTotal);
            tvUnitBadge = itemView.findViewById(R.id.tvUnitBadge);
            btnInc = itemView.findViewById(R.id.btnIncrease);
            btnDec = itemView.findViewById(R.id.btnDecrease);
        }
    }
}
