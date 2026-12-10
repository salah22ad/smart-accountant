package com.hpp.accountantpro.ui.main;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemActivityBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * محول قائمة النشاطات الأخيرة للوحة التحكم
 */
public class ActivityAdapter extends RecyclerView.Adapter<ActivityAdapter.ActivityViewHolder> {
    public ActivityAdapter() {
    }

    public ActivityAdapter(OnActivityClickListener listener) {
        this.listener = listener;
    }


    private List<MainViewModel.ActivityItem> activities = new ArrayList<>();
    private OnActivityClickListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

    /**
     * واجهة الاستماع لأحداث النقر
     */
    public interface OnActivityClickListener {
        void onActivityClick(MainViewModel.ActivityItem activity);
    }

    public void setOnActivityClickListener(OnActivityClickListener listener) {
        this.listener = listener;
    }

    public void setActivities(List<MainViewModel.ActivityItem> newActivities) {
        activities.clear();
        activities.addAll(newActivities);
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
        return new ActivityViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ActivityViewHolder holder, int position) {
        MainViewModel.ActivityItem activity = activities.get(position);
        holder.bind(activity);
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
            // تعيين العنوان والوصف باستخدام المعرّفات الموجودة في الـ layout
            binding.tvActivityTitle.setText(activity.title);
            binding.tvActivityDescription.setText(activity.description);

            // تعيين الأيقونة حسب نوع النشاط
            binding.ivActivityIcon.setImageResource(activity.getIconResource());
            binding.ivActivityIcon.setColorFilter(ContextCompat.getColor(
                    itemView.getContext(), activity.getTypeIconColor()));

            // تعيين لون مؤشر الحالة
            binding.statusIndicator.setBackgroundColor(ContextCompat.getColor(
                    itemView.getContext(), activity.getStatusColor()));

            // تعيين الوقت
            binding.tvActivityTime.setText(timeFormat.format(new Date(activity.timestamp)));

            // تعيين المبلغ مع اللون المناسب
            String amountText = formatAmount(activity.amount);
            binding.tvAmount.setText(amountText);
            binding.tvAmount.setTextColor(ContextCompat.getColor(
                    itemView.getContext(), activity.getStatusColor()));

            // تعيين مستمع النقر
            binding.cardActivity.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onActivityClick(activity);
                }
            });
        }

        private String formatAmount(double amount) {
            String prefix = amount >= 0 ? "+" : "";
            return prefix + String.format(Locale.getDefault(), "%,.2f", Math.abs(amount));
        }
    }
}
