package com.hpp.accountantpro.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemStatsCardBinding;
import com.hpp.accountantpro.utils.PrefsManager;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * محول بطاقات الإحصائيات للوحة التحكم
 * يعرض البطاقات الإحصائية بشكل قابل لإعادة الاستخدام
 */
public class StatsCardAdapter extends RecyclerView.Adapter<StatsCardAdapter.StatsViewHolder> {

    // قائمة البطاقات
    private List<StatsCardData> cards = new ArrayList<>();

    // واجهة للاستماع لأحداث النقر
    private OnStatsClickListener listener;

    // مدير الإعدادات لتنسيق العملة
    private PrefsManager prefsManager;

    /**
     * أنواع البطاقات الإحصائية
     */
    public enum CardType {
        CURRENCY,      // تنسيق كعملة
        COUNT,         // رقم صحيح
        PERCENTAGE,    // نسبة مئوية
        DECIMAL        // رقم عشري
    }

    /**
     * واجهة الاستماع لأحداث النقر على البطاقات
     */
    public interface OnStatsClickListener {
        void onStatsClick(StatsCardData card);
    }

    /**
     * فئة البيانات للبطاقة الإحصائية
     */
    public static class StatsCardData {
        public String id;
        public String title;
        public double value;
        public int iconRes;
        public int backgroundColor;
        public double changePercent;
        public boolean showChange;
        public boolean isPositiveChange;
        public CardType cardType;

        public StatsCardData() {
            this.cardType = CardType.CURRENCY;
        }

        public StatsCardData(String id, String title, double value, int iconRes) {
            this.id = id;
            this.title = title;
            this.value = value;
            this.iconRes = iconRes;
            this.showChange = false;
            this.cardType = CardType.CURRENCY;
        }

        public StatsCardData(String id, String title, double value, int iconRes,
                            double changePercent, boolean isPositiveChange) {
            this.id = id;
            this.title = title;
            this.value = value;
            this.iconRes = iconRes;
            this.changePercent = changePercent;
            this.showChange = true;
            this.isPositiveChange = isPositiveChange;
            this.cardType = CardType.CURRENCY;
        }

        public StatsCardData(String id, String title, double value, int iconRes,
                            double changePercent, boolean isPositiveChange, CardType cardType) {
            this.id = id;
            this.title = title;
            this.value = value;
            this.iconRes = iconRes;
            this.changePercent = changePercent;
            this.showChange = true;
            this.isPositiveChange = isPositiveChange;
            this.cardType = cardType;
        }
    }

    public void setPrefsManager(PrefsManager prefsManager) {
        this.prefsManager = prefsManager;
    }

    @NonNull
    @Override
    public StatsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemStatsCardBinding binding = ItemStatsCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new StatsViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull StatsViewHolder holder, int position) {
        StatsCardData card = cards.get(position);
        holder.bind(card);
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    /**
     * تحديث قائمة البطاقات
     */
    public void setCards(List<StatsCardData> newCards) {
        cards.clear();
        cards.addAll(newCards);
        notifyDataSetChanged();
    }

    /**
     * تعيين مستمع النقرات
     */
    public void setOnStatsClickListener(OnStatsClickListener listener) {
        this.listener = listener;
    }

    /**
     * تنسيق القيمة حسب نوع البطاقة
     */
    private String formatValue(double value, CardType type) {
        switch (type) {
            case COUNT:
                return String.format(Locale.getDefault(), "%,d", (int) value);
            case PERCENTAGE:
                return String.format(Locale.getDefault(), "%.1f%%", value);
            case DECIMAL:
                return String.format(Locale.getDefault(), "%,.2f", value);
            case CURRENCY:
            default:
                return formatCurrency(value);
        }
    }

    /**
     * تنسيق القيمة كعملة
     */
    private String formatCurrency(double value) {
        if (prefsManager != null) {
            return com.hpp.accountantpro.utils.UIHelper.formatCurrency(value, prefsManager);
        }
        return NumberFormat.getCurrencyInstance(Locale.getDefault()).format(value);
    }

    /**
     * فئة ViewHolder للبطاقة
     */
    class StatsViewHolder extends RecyclerView.ViewHolder {
        private final ItemStatsCardBinding binding;

        StatsViewHolder(ItemStatsCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(StatsCardData card) {
            // تعيين العنوان
            binding.tvTitle.setText(card.title);

            // تعيين القيمة مع تنسيق حسب النوع
            binding.tvValue.setText(formatValue(card.value, card.cardType));

            // تعيين الأيقونة
            if (card.iconRes != 0) {
                binding.ivIcon.setImageResource(card.iconRes);
            }

            // تعيين مؤشر التغير
            if (card.showChange) {
                binding.llChangeIndicator.setVisibility(View.VISIBLE);
                binding.tvChangePercent.setText(String.format(Locale.getDefault(),
                        "%s%.1f%%",
                        card.isPositiveChange ? "+" : "-",
                        Math.abs(card.changePercent)));

                // تغيير لون السهم واللون حسب نوع التغير
                int color = card.isPositiveChange ?
                        ContextCompat.getColor(itemView.getContext(), R.color.colorPositive) :
                        ContextCompat.getColor(itemView.getContext(), R.color.colorNegative);
                binding.tvChangePercent.setTextColor(color);
                binding.ivChangeArrow.setColorFilter(color);
            } else {
                binding.llChangeIndicator.setVisibility(View.GONE);
            }

            // تعيين لون الخلفية
            if (card.backgroundColor != 0) {
                binding.cardStats.setCardBackgroundColor(card.backgroundColor);
            }

            // تعيين مستمع النقر
            binding.cardStats.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onStatsClick(card);
                }
            });
        }
    }
}
