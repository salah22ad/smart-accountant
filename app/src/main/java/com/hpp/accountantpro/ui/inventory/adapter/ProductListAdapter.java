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
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ProductListAdapter extends RecyclerView.Adapter<ProductListAdapter.ViewHolder> {

    private List<ProductWithStock> items = new ArrayList<>();
    private Map<String, List<UnitConversionHelper.UnitSpec>> unitsMap = new HashMap<>();
    private final OnProductClickListener listener;

    public interface OnProductClickListener {
        void onProductClick(ProductWithStock product);
    }

    public ProductListAdapter(OnProductClickListener listener) {
        this.listener = listener;
    }

    public void setList(List<ProductWithStock> list) {
        this.items = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    public void setUnitsMap(Map<String, List<UnitConversionHelper.UnitSpec>> map) {
        this.unitsMap = map != null ? map : new HashMap<>();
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
        holder.tvPrice.setText(String.format(Locale.US, "%,.2f", item.product.sellPriceRetail));

        // عرض الرصيد الذكي (مثال: 9 كرتون + 21 حبة)
        List<UnitConversionHelper.UnitSpec> extraUnits = unitsMap.get(item.product.id);
        String smartStock = UnitConversionHelper.formatSmartStockBreakdown(
                item.totalQuantity, item.product.unitName, extraUnits);
        holder.tvStock.setText(holder.itemView.getContext().getString(R.string.label_quantity_value, smartStock));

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
