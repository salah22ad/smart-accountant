package com.hpp.accountantpro.ui.inventory.adapter;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.models.ProductWithStock;
import java.util.ArrayList;
import java.util.List;

public class ProductListAdapter extends RecyclerView.Adapter<ProductListAdapter.ViewHolder> {

    private List<ProductWithStock> items = new ArrayList<>();
    private final OnProductClickListener listener;

    public interface OnProductClickListener {
        void onProductClick(ProductWithStock product);
    }

    public ProductListAdapter(OnProductClickListener listener) {
        this.listener = listener;
    }

    public void setList(List<ProductWithStock> list) {
        this.items = list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ProductWithStock item = items.get(position);

        holder.tvName.setText(item.product.name);
        holder.tvBarcode.setText(item.product.barcode != null ? item.product.barcode : "-");
        holder.tvPrice.setText(String.format("%,.0f", item.product.sellPriceRetail));

        // عرض الكمية الكلية في كل المخازن
        holder.tvStock.setText(holder.itemView.getContext().getString(R.string.label_quantity_value, String.valueOf(item.totalQuantity)));

        if (item.product.imagePath != null && !item.product.imagePath.isEmpty()) {
            try {
                holder.ivImage.setImageURI(Uri.parse(item.product.imagePath));
            } catch (Exception e) {
                holder.ivImage.setImageResource(R.drawable.ic_shopping_cart);
            }
        } else {
            holder.ivImage.setImageResource(R.drawable.ic_shopping_cart);
        }

        holder.itemView.setOnClickListener(v -> listener.onProductClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvBarcode, tvPrice, tvStock;
        ImageView ivImage;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvProductName);
            tvBarcode = itemView.findViewById(R.id.tvBarcode);
            tvPrice = itemView.findViewById(R.id.tvPrice);
            tvStock = itemView.findViewById(R.id.tvStock);
            ivImage = itemView.findViewById(R.id.ivProductImage);
        }
    }
}