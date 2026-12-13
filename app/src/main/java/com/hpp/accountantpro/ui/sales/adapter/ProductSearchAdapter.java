package com.hpp.accountantpro.ui.sales.adapter;

import com.hpp.accountantpro.R;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.data.models.ProductWithStock; // نستخدم النموذج مع الرصيد
import java.util.ArrayList;
import java.util.List;

public class ProductSearchAdapter extends RecyclerView.Adapter<ProductSearchAdapter.ViewHolder> {

    private List<ProductWithStock> originalList = new ArrayList<>();
    private List<ProductWithStock> filteredList = new ArrayList<>();
    private final OnProductClickListener listener;

    public interface OnProductClickListener {
        void onProductClick(ProductWithStock item);
    }

    public ProductSearchAdapter(OnProductClickListener listener) {
        this.listener = listener;
    }

    public void setProducts(List<ProductWithStock> products) {
        this.originalList = new ArrayList<>(products);
        this.filteredList = new ArrayList<>(products);
        notifyDataSetChanged();
    }

    // --- الفلترة الذكية ---
    public void filter(String query) {
        filteredList.clear();
        if (query.isEmpty()) {
            filteredList.addAll(originalList);
        } else {
            String lowerQuery = query.toLowerCase().trim();
            for (ProductWithStock item : originalList) {
                boolean matchName = item.product.name.toLowerCase().contains(lowerQuery);
                boolean matchBarcode = item.product.barcode != null && item.product.barcode.contains(lowerQuery);
                // بحث بجزء من السعر
                boolean matchPrice = String.valueOf((int)item.product.sellPriceRetail).contains(lowerQuery);

                if (matchName || matchBarcode || matchPrice) {
                    filteredList.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // نستخدم تصميم بسيط للقائمة المنسدلة (Dropdown)
        View view = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ProductWithStock item = filteredList.get(position);
        holder.text1.setText(item.product.name);

        String info = holder.itemView.getContext().getString(
                R.string.product_search_info,
                String.valueOf(item.product.sellPriceRetail),
                String.valueOf(item.totalQuantity)) +
                (item.product.barcode != null ? " | " + item.product.barcode : "");
        holder.text2.setText(info);

        holder.itemView.setOnClickListener(v -> listener.onProductClick(item));
    }

    @Override
    public int getItemCount() { return filteredList.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView text1, text2;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            text1 = itemView.findViewById(android.R.id.text1);
            text2 = itemView.findViewById(android.R.id.text2);
        }
    }
}