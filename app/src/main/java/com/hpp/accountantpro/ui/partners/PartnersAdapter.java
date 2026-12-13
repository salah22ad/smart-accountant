package com.hpp.accountantpro.ui.partners;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PartnersAdapter extends RecyclerView.Adapter<PartnersAdapter.ViewHolder> {

    private List<Partner> list = new ArrayList<>();
    private final OnPartnerClickListener listener;
    private OnPartnerEditListener editListener;

    public interface OnPartnerClickListener {
        void onClick(Partner partner);
    }

    public interface OnPartnerEditListener {
        void onEdit(Partner partner);
    }

    public PartnersAdapter(OnPartnerClickListener listener) {
        this.listener = listener;
    }

    public PartnersAdapter(OnPartnerClickListener listener, OnPartnerEditListener editListener) {
        this.listener = listener;
        this.editListener = editListener;
    }

    public void setList(List<Partner> list) {
        this.list = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_partner_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Partner partner = list.get(position);
        holder.tvName.setText(partner.name != null ? partner.name : "-");
        holder.tvPhone.setText(partner.phone != null && !partner.phone.isEmpty() ? partner.phone : "-");
        holder.tvBalance.setText(String.format(Locale.US, "%,.2f", partner.currentBalance));

        boolean isSupplier = "SUPPLIER".equals(partner.type);
        if (isSupplier) {
            holder.ivIcon.setImageResource(R.drawable.ic_local_shipping);
            ImageViewCompat.setImageTintList(holder.ivIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(holder.itemView.getContext(), R.color.icon_purchases)));
            holder.tvBalance.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    partner.currentBalance > 0 ? R.color.debit_color : R.color.credit_color));
        } else {
            holder.ivIcon.setImageResource(R.drawable.ic_person);
            ImageViewCompat.setImageTintList(holder.ivIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(holder.itemView.getContext(), R.color.icon_partners)));
            holder.tvBalance.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    partner.currentBalance > 0 ? R.color.credit_color : R.color.primary_color));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onClick(partner);
        });

        if (holder.btnEdit != null) {
            holder.btnEdit.setOnClickListener(v -> {
                if (editListener != null) editListener.onEdit(partner);
            });
        }
    }

    @Override
    public int getItemCount() { return list.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvPhone, tvBalance;
        ImageView ivIcon;
        ImageButton btnEdit;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvPartnerName);
            tvPhone = itemView.findViewById(R.id.tvPhone);
            tvBalance = itemView.findViewById(R.id.tvBalance);
            ivIcon = itemView.findViewById(R.id.ivTypeIcon);
            btnEdit = itemView.findViewById(R.id.btnEditPartner);
        }
    }
}
