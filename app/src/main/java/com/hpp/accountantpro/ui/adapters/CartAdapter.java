package com.hpp.accountantpro.ui.adapters;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.ItemCartBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * محول سلة المشتريات لنقطة البيع
 * يعرض عناصر الفاتورة في السلة مع إمكانية الحذف والتعديل
 */
public class CartAdapter extends RecyclerView.Adapter<CartAdapter.CartViewHolder> {
    public CartAdapter(CartItemListener listener) {
        this.listener = listener;
    }


    // قائمة عناصر السلة
    private List<InvoiceDetailItem> items = new ArrayList<>();

    // مستمعي الأحداث
    private CartItemListener listener;

    /**
     * واجهة الاستماع لأحداث عنصر السلة
     */
    public interface CartItemListener {
        void onIncrement(InvoiceDetailItem item);
        void onDecrement(InvoiceDetailItem item);
        void onRemove(InvoiceDetailItem item);
        void onItemClick(InvoiceDetailItem item);
    }

    @NonNull
    @Override
    public CartViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCartBinding binding = ItemCartBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new CartViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CartViewHolder holder, int position) {
        InvoiceDetailItem item = items.get(position);
        holder.bind(item);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    /**
     * تحديث قائمة العناصر
     */
    public void setItems(List<InvoiceDetailItem> newItems) {
        items.clear();
        items.addAll(newItems != null ? newItems : new ArrayList<>());
        notifyDataSetChanged();
    }

    /**
     * إضافة عنصر جديد
     */
    public void addItem(InvoiceDetailItem item) {
        items.add(item);
        notifyItemInserted(items.size() - 1);
    }

    /**
     * حذف عنصر
     */
    public void removeItem(int position) {
        if (position >= 0 && position < items.size()) {
            items.remove(position);
            notifyItemRemoved(position);
            notifyItemRangeChanged(position, items.size());
        }
    }

    /**
     * حذف عنصر بالمعرف
     */
    public void removeItemById(String itemId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(itemId)) {
                removeItem(i);
                break;
            }
        }
    }

    /**
     * تحديث عنصر
     */
    public void updateItem(int position, InvoiceDetailItem item) {
        if (position >= 0 && position < items.size()) {
            items.set(position, item);
            notifyItemChanged(position);
        }
    }

    /**
     * تحديث عنصر بالمعرف
     */
    public void updateItemById(String itemId, InvoiceDetailItem updatedItem) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(itemId)) {
                items.set(i, updatedItem);
                notifyItemChanged(i);
                break;
            }
        }
    }

    /**
     * حساب إجمالي السلة
     */
    public double getTotal() {
        double total = 0;
        for (InvoiceDetailItem item : items) {
            total += item.total;
        }
        return total;
    }

    /**
     * التحقق من وجود عناصر
     */
    public boolean isEmpty() {
        return items.isEmpty();
    }

    /**
     * مسح جميع العناصر
     */
    public void clear() {
        int size = items.size();
        items.clear();
        notifyItemRangeRemoved(0, size);
    }

    /**
     * تعيين مستمع الأحداث
     */
    public void setCartItemListener(CartItemListener listener) {
        this.listener = listener;
    }

    /**
     * فئة ViewHolder للعنصر
     */
    class CartViewHolder extends RecyclerView.ViewHolder {
        private final ItemCartBinding binding;

        CartViewHolder(ItemCartBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(InvoiceDetailItem item) {
            // تعيين اسم المنتج
            binding.tvProductName.setText(item.productName != null ? item.productName : itemView.getContext().getString(R.string.default_item_label));

            // تعيين معلومات السعر والكمية
            String priceInfo = String.format(Locale.getDefault(),
                    "%.0f × %s",
                    item.quantity,
                    formatCurrency(item.price));
            binding.tvPriceInfo.setText(priceInfo);

            // تعيين الإجمالي
            binding.tvTotal.setText(formatCurrency(item.total));

            // تعيين الصورة
            binding.ivProductThumb.setImageResource(R.drawable.ic_product_placeholder);

            // تعيين مستمعي النقر
            binding.cardCartItem.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemClick(item);
                }
            });

            binding.btnDelete.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onRemove(item);
                }
            });
        }

        private String formatCurrency(double amount) {
            return String.format(Locale.getDefault(), "%,.2f", amount);
        }
    }
}
