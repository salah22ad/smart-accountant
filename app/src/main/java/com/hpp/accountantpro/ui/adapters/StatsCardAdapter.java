package com.hpp.accountantpro.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemStatsCardBinding;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.PrefsManager;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class StatsCardAdapter extends RecyclerView.Adapter<StatsCardAdapter.StatsViewHolder> {

    private final List<StatsCardData> cards = new ArrayList<>();
    private OnStatsClickListener listener;
    private PrefsManager prefsManager;
    private int uniformHeight;
    private boolean privacyMode = false;

    public enum CardType { CURRENCY, COUNT, PERCENTAGE, DECIMAL }

    public interface OnStatsClickListener {
        void onStatsClick(StatsCardData card);
    }

    public static class StatsCardData {
        public String id;
        public int titleRes;
        public String title;
        public double value;
        public int iconRes;
        public int backgroundColor;
        public double changePercent;
        public boolean showChange;
        public boolean isPositiveChange;
        public CardType cardType;

        public StatsCardData() { this.cardType = CardType.CURRENCY; }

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
            this(id, title, value, iconRes, changePercent, isPositiveChange, CardType.CURRENCY);
        }

        public StatsCardData(String id, String title, double value, int iconRes,
                             double changePercent, boolean isPositiveChange, CardType cardType) {
            this.id = id;
            this.title = title;
            this.value = value;
            this.iconRes = iconRes;
            this.changePercent = changePercent;
            this.showChange = Math.abs(changePercent) >= 0.1;
            this.isPositiveChange = isPositiveChange;
            this.cardType = cardType;
        }

        public StatsCardData(String id, int titleRes, double value, int iconRes,
                             double changePercent, boolean isPositiveChange, CardType cardType) {
            this(id, "", value, iconRes, changePercent, isPositiveChange, cardType);
            this.titleRes = titleRes;
        }
    }

    public void setPrefsManager(PrefsManager prefsManager) {
        this.prefsManager = prefsManager;
    }

    public void setPrivacyMode(boolean enabled) {
        if (this.privacyMode != enabled) {
            uniformHeight=0;
            this.privacyMode = enabled;
            notifyDataSetChanged();
        }
    }

    @NonNull
    @Override
    public StatsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemStatsCardBinding binding = ItemStatsCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        AppFontHelper.applyFontToViewTree(parent.getContext(), binding.getRoot());
        return new StatsViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull StatsViewHolder holder, int position) {
        // The horizontal row contains a bounded set of dashboard metrics.
        // Measure even the offscreen titles before displaying the first card.
        if(uniformHeight==0){
            View view=holder.itemView;
            int width=View.MeasureSpec.makeMeasureSpec(view.getLayoutParams().width,View.MeasureSpec.EXACTLY);
            for(StatsCardData card:cards){
                holder.bind(card);
                view.forceLayout();
                view.measure(width,View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                uniformHeight=Math.max(uniformHeight,view.getMeasuredHeight());
            }
        }
        holder.itemView.getLayoutParams().height=uniformHeight;
        holder.bind(cards.get(position));
    }

    @Override
    public int getItemCount() { return cards.size(); }

    public void setCards(List<StatsCardData> newCards) {
        uniformHeight=0;
        cards.clear();
        if (newCards != null) cards.addAll(newCards);
        notifyDataSetChanged();
    }

    public void setOnStatsClickListener(OnStatsClickListener listener) {
        this.listener = listener;
    }

    private String formatNumericOnly(double value, CardType type) {
        if (privacyMode && type == CardType.CURRENCY) return "••••••";
        switch (type) {
            case COUNT: return String.format(Locale.US, "%,d", (int) Math.round(value));
            case PERCENTAGE: return String.format(Locale.US, "%.1f%%", value);
            case DECIMAL:
            case CURRENCY:
            default: return com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(value);
        }
    }

    private String resolveUnitLabel(Context ctx, StatsCardData card) {
        if (card.cardType == CardType.CURRENCY) {
            String sym = prefsManager != null ? prefsManager.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "") : "";
            String code = prefsManager != null ? prefsManager.getString(PrefsManager.KEY_CURRENCY_CODE, "") : "";
            return sym.isEmpty() ? ctx.getString(R.string.local_currency_symbol)
                    : com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(code, sym);
        }
        if ("top".equals(card.id)) return "";
        if ("inventory".equals(card.id)) return ctx.getString(R.string.label_items_unit);
        if ("orders".equals(card.id)) return ctx.getString(R.string.label_invoices_unit);
        return "";
    }

    class StatsViewHolder extends RecyclerView.ViewHolder {
        private final ItemStatsCardBinding binding;

        StatsViewHolder(ItemStatsCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(StatsCardData card) {
            Context ctx = itemView.getContext();
            binding.tvTitle.setText(card.titleRes != 0 ? ctx.getString(card.titleRes) : card.title);
            binding.tvValue.setText(formatNumericOnly(card.value, card.cardType));
            binding.tvUnitLabel.setText(resolveUnitLabel(ctx, card));

            int valueColor = ContextCompat.getColor(ctx, R.color.primary_text_color);
            int iconColor = ContextCompat.getColor(ctx, R.color.primary_color);
            if ("profit".equals(card.id)) {
                valueColor = ContextCompat.getColor(ctx, R.color.primary_color);
                iconColor = ContextCompat.getColor(ctx, R.color.primary_color);
            } else if ("inventory".equals(card.id)) {
                valueColor = ContextCompat.getColor(ctx, R.color.warning_color);
                iconColor = ContextCompat.getColor(ctx, R.color.warning_color);
            }
            binding.tvValue.setTextColor(valueColor);
            if (card.iconRes != 0) {
                binding.ivIcon.setImageResource(card.iconRes);
                binding.ivIcon.setColorFilter(iconColor);
            }

            if (card.showChange && !privacyMode) {
                binding.llChangeIndicator.setVisibility(View.VISIBLE);
                binding.tvChangePercent.setText(String.format(Locale.US, "%s%.1f%%",
                        card.isPositiveChange ? "+" : "-", Math.abs(card.changePercent)));
                int color = ContextCompat.getColor(ctx, card.isPositiveChange ? R.color.colorPositive : R.color.colorNegative);
                binding.tvChangePercent.setTextColor(color);
            } else {
                binding.llChangeIndicator.setVisibility(View.GONE);
            }

            binding.cardStats.setOnClickListener(v -> {
                if (listener != null) listener.onStatsClick(card);
            });
        }
    }
}
