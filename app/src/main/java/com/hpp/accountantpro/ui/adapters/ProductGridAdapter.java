package com.hpp.accountantpro.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.databinding.ItemProductGridBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * محول شبكة المنتجات لنقطة البيع
 * يعرض المنتجات في شكل شبكة مع صور وأسعار
 */
public class ProductGridAdapter extends RecyclerView.Adapter<ProductGridAdapter.ProductViewHolder> {
    public ProductGridAdapter(OnProductClickListener listener) {
        this.listener = listener;
    }


    // قائمة المنتجات
    private List<Product> products = new ArrayList<>();

    // قائمة الكميات المتاحة
    private List<Double> availableStock = new ArrayList<>();

    // مستمع النقرات
    private OnProductClickListener listener;

    /**
     * واجهة الاستماع لأحداث النقر على المنتج
     */
    public interface OnProductClickListener {
        void onProductClick(Product product, double availableQuantity);
    }

    @NonNull
    @Override
    public ProductViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemProductGridBinding binding = ItemProductGridBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ProductViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ProductViewHolder holder, int position) {
        Product product = products.get(position);
        double stock = availableStock.size() > position ? availableStock.get(position) : 0;
        holder.bind(product, stock);
    }

    @Override
    public int getItemCount() {
        return products.size();
    }

    /**
     * تحديث قائمة المنتجات
     */
    public void setProducts(List<Product> newProducts) {
        products.clear();
        products.addAll(newProducts);
        availableStock.clear();
        for (int i = 0; i < newProducts.size(); i++) {
            availableStock.add(Double.MAX_VALUE); // قيمة افتراضية
        }
        notifyDataSetChanged();
    }

    /**
     * تحديث قائمة المنتجات مع المخزون
     */
    public void setProductsWithStock(List<Product> newProducts, List<Double> stock) {
        products.clear();
        products.addAll(newProducts);
        availableStock.clear();
        availableStock.addAll(stock);
        notifyDataSetChanged();
    }

    /**
     * تعيين مستمع النقرات
     */
    public void setOnProductClickListener(OnProductClickListener listener) {
        this.listener = listener;
    }

    /**
     * فئة ViewHolder للمنتج
     */
    class ProductViewHolder extends RecyclerView.ViewHolder {
        private final ItemProductGridBinding binding;

        ProductViewHolder(ItemProductGridBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Product product, double availableQuantity) {
            // تعيين اسم المنتج
            binding.tvProductName.setText(product.name != null ? product.name : "");

            // تعيين السعر مع تنسيق العملة
            binding.tvPrice.setText(String.format(Locale.getDefault(), "%,.2f", product.sellPriceRetail));

            // تعيين صورة المنتج
            if (product.imagePath != null && !product.imagePath.isEmpty()) {
                // يمكن استخدام Glide أو Picasso هنا لتحميل الصورة
                // Glide.with(binding.ivProductImage.getContext())
                //     .load(product.imagePath)
                //     .placeholder(R.drawable.ic_product_placeholder)
                //     .into(binding.ivProductImage);
                binding.ivProductImage.setImageResource(R.drawable.ic_product_placeholder);
            } else {
                binding.ivProductImage.setImageResource(R.drawable.ic_product_placeholder);
            }

            // عرض مؤشر المخزون المنخفض
            if (availableQuantity <= 0) {
                binding.tvStockIndicator.setVisibility(View.VISIBLE);
                binding.tvStockIndicator.setText(R.string.out_of_stock);
                binding.tvStockIndicator.setBackgroundResource(R.drawable.bg_stock_indicator_out);
            } else if (availableQuantity <= 10) {
                binding.tvStockIndicator.setVisibility(View.VISIBLE);
                binding.tvStockIndicator.setText(R.string.low_stock);
                binding.tvStockIndicator.setBackgroundResource(R.drawable.bg_stock_indicator);
            } else {
                binding.tvStockIndicator.setVisibility(View.GONE);
            }

            // تعيين مستمع النقر
            binding.cardProduct.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onProductClick(product, availableQuantity);
                }
            });

            // تغيير شفافية المنتج إذا كان غير متوفر
            if (availableQuantity <= 0) {
                binding.cardProduct.setAlpha(0.5f);
                binding.cardProduct.setClickable(false);
            } else {
                binding.cardProduct.setAlpha(1.0f);
                binding.cardProduct.setClickable(true);
            }
        }
    }
}
