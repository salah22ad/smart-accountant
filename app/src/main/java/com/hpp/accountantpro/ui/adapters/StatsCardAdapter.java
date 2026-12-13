package com.hpp.accountantpro.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemStatsCardBinding;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class StatsCardAdapter extends RecyclerView.Adapter<StatsCardAdapter.StatsViewHolder> {

    private final List<StatsCardData> cards = new ArrayList<>();
    private OnStatsClickListener listener;
    private PrefsManager prefsManager;
    private boolean privacyMode = false;

    public enum CardType {
        CURRENCY,
        COUNT,
        PERCENTAGE,
        DECIMAL
    }

    public interface OnStatsClickListener {
        void onStatsClick(StatsCardData card);
    }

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
            this.showChange = Math.abs(changePercent) >= 0.1;
            this.isPositiveChange = isPositiveChange;
            this.cardType = cardType;
        }
    }

    public void setPrefsManager(PrefsManager prefsManager) {
        this.prefsManager = prefsManager;
    }

    public void setPrivacyMode(boolean enabled) {
        if (this.privacyMode != enabled) {
            this.privacyMode = enabled;
            notifyDataSetChanged();
        }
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
        holder.bind(cards.get(position));
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    public void setCards(List<StatsCardData> newCards) {
        cards.clear();
        if (newCards != null) cards.addAll(newCards);
        notifyDataSetChanged();
    }

    public void setOnStatsClickListener(OnStatsClickListener listener) {
        this.listener = listener;
    }

    private String formatValue(double value, CardType type) {
        if (privacyMode && type == CardType.CURRENCY) {
            return "••••••";
        }
        switch (type) {
            case COUNT:
                return String.format(Locale.US, "%,d", (int) Math.round(value));
            case PERCENTAGE:
                return String.format(Locale.US, "%.1f%%", value);
            case DECIMAL:
                return String.format(Locale.US, "%,.2f", value);
            case CURRENCY:
            default:
                return UIHelper.formatCurrency(value, prefsManager);
        }
    }

    class StatsViewHolder extends RecyclerView.ViewHolder {
        private final ItemStatsCardBinding binding;

        StatsViewHolder(ItemStatsCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(StatsCardData card) {
            binding.tvTitle.setText(card.title);
            binding.tvValue.setText(formatValue(card.value, card.cardType));

            if (card.iconRes != 0) {
                binding.ivIcon.setImageResource(card.iconRes);
            }

            if (card.showChange && !privacyMode) {
                binding.llChangeIndicator.setVisibility(View.VISIBLE);
                binding.tvChangePercent.setText(String.format(Locale.US,
                        "%s%.1f%%",
                        card.isPositiveChange ? "+" : "-",
                        Math.abs(card.changePercent)));
                int color = card.isPositiveChange
                        ? ContextCompat.getColor(itemView.getContext(), R.color.colorPositive)
                        : ContextCompat.getColor(itemView.getContext(), R.color.colorNegative);
                binding.tvChangePercent.setTextColor(color);
                binding.ivChangeArrow.setColorFilter(color);
                binding.ivChangeArrow.setRotation(card.isPositiveChange ? 0f : 180f);
            } else {
                binding.llChangeIndicator.setVisibility(View.GONE);
            }

            if (card.backgroundColor != 0) {
                binding.cardStats.setCardBackgroundColor(card.backgroundColor);
            }

            binding.cardStats.setOnClickListener(v -> {
                if (listener != null) listener.onStatsClick(card);
            });
        }
    }
}
