package com.hpp.accountantpro.ui.main;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.databinding.ItemActivityBinding;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ActivityAdapter extends RecyclerView.Adapter<ActivityAdapter.ActivityViewHolder> {

    private final List<MainViewModel.ActivityItem> activities = new ArrayList<>();
    private OnActivityClickListener listener;
    private boolean privacyMode = false;

    public ActivityAdapter() {}

    public ActivityAdapter(OnActivityClickListener listener) {
        this.listener = listener;
    }

    public interface OnActivityClickListener {
        void onActivityClick(MainViewModel.ActivityItem activity);
    }

    public void setOnActivityClickListener(OnActivityClickListener listener) {
        this.listener = listener;
    }

    public void setPrivacyMode(boolean enabled) {
        if (this.privacyMode != enabled) {
            this.privacyMode = enabled;
            notifyDataSetChanged();
        }
    }

    public void setActivities(List<MainViewModel.ActivityItem> newActivities) {
        activities.clear();
        if (newActivities != null) activities.addAll(newActivities);
        notifyDataSetChanged();
    }

    public void addActivity(MainViewModel.ActivityItem activity) {
        activities.add(0, activity);
        notifyItemInserted(0);
    }

    @NonNull
    @Override
    public ActivityViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemActivityBinding binding = ItemActivityBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        com.hpp.accountantpro.utils.AppFontHelper.applyFontToViewTree(parent.getContext(), binding.getRoot());
        return new ActivityViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ActivityViewHolder holder, int position) {
        holder.bind(activities.get(position));
    }

    @Override
    public int getItemCount() {
        return activities.size();
    }

    class ActivityViewHolder extends RecyclerView.ViewHolder {
        private final ItemActivityBinding binding;

        ActivityViewHolder(ItemActivityBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(MainViewModel.ActivityItem activity) {
            binding.tvActivityTitle.setText(activity.title);
            binding.tvActivityDescription.setText(activity.description);

            binding.ivActivityIcon.setImageResource(activity.getIconResource());
            binding.ivActivityIcon.setColorFilter(ContextCompat.getColor(
                    itemView.getContext(), activity.getTypeIconColor()));

            binding.statusIndicator.setBackgroundColor(ContextCompat.getColor(
                    itemView.getContext(), activity.getStatusColor()));

            binding.tvActivityTime.setText(UIHelper.formatRelativeTime(itemView.getContext(), activity.timestamp));

            binding.tvAmount.setText(privacyMode ? "••••" : formatAmount(activity.amount));
            binding.tvAmount.setTextColor(ContextCompat.getColor(
                    itemView.getContext(), activity.getStatusColor()));

            binding.cardActivity.setOnClickListener(v -> {
                if (listener != null) listener.onActivityClick(activity);
            });
        }

        private String formatAmount(double amount) {
            String prefix = amount >= 0 ? "+" : "-";
            return prefix + String.format(Locale.US, "%,.2f", Math.abs(amount));
        }
    }
}
