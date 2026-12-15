package com.hpp.accountantpro.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.AppNotification;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppFontHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * شيت الإشعارات والتنبيهات التعبيري (Android 17 Material 3 Expressive)
 * يطابق openNotificationsSheet في صفحة الرؤية.
 */
public class NotificationsBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public static NotificationsBottomSheet newInstance() {
        return new NotificationsBottomSheet();
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_notifications;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        RecyclerView rv = contentView.findViewById(R.id.rvNotifications);
        View emptyCard = contentView.findViewById(R.id.cardEmptyNotifications);

        NotificationsAdapter adapter = new NotificationsAdapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        AppDatabase.getDatabase(requireContext())
                .notificationDao()
                .getAllNotifications()
                .observe(getViewLifecycleOwner(), list -> {
                    boolean empty = (list == null || list.isEmpty());
                    emptyCard.setVisibility(empty ? View.VISIBLE : View.GONE);
                    rv.setVisibility(empty ? View.GONE : View.VISIBLE);
                    if (!empty) {
                        adapter.setItems(list);
                    }
                });
    }

    private static class NotificationsAdapter extends RecyclerView.Adapter<NotificationsAdapter.VH> {
        private final List<AppNotification> items = new ArrayList<>();

        void setItems(List<AppNotification> list) {
            items.clear();
            if (list != null) {
                items.addAll(list);
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_notification_card, parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AppNotification n = items.get(position);
            h.tvTitle.setText(n.title != null ? n.title : "");
            h.tvMessage.setText(n.message != null ? n.message : "");

            int bgColorRes = R.color.pastel_emerald_bg;
            int tintColorRes = R.color.primary_color;
            int iconRes = R.drawable.ic_notifications;

            if ("ALERT".equalsIgnoreCase(n.type)) {
                bgColorRes = R.color.pastel_amber_bg;
                tintColorRes = R.color.icon_warning;
                iconRes = R.drawable.ic_warning;
            } else if ("TRANSACTION".equalsIgnoreCase(n.type)) {
                bgColorRes = R.color.pastel_indigo_bg;
                tintColorRes = R.color.icon_accounts;
                iconRes = R.drawable.ic_receipt;
            }

            h.cardIcon.setCardBackgroundColor(ContextCompat.getColor(h.itemView.getContext(), bgColorRes));
            h.ivIcon.setImageResource(iconRes);
            h.ivIcon.setColorFilter(ContextCompat.getColor(h.itemView.getContext(), tintColorRes));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final MaterialCardView cardIcon;
            final ImageView ivIcon;
            final TextView tvTitle;
            final TextView tvMessage;

            VH(@NonNull View itemView) {
                super(itemView);
                cardIcon = itemView.findViewById(R.id.cardNotifIcon);
                ivIcon = itemView.findViewById(R.id.ivNotifIcon);
                tvTitle = itemView.findViewById(R.id.tvNotifTitle);
                tvMessage = itemView.findViewById(R.id.tvNotifMessage);
            }
        }
    }
}
