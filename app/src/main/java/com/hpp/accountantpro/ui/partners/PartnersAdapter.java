package com.hpp.accountantpro.ui.partners;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import java.util.ArrayList;
import java.util.List;

public class PartnersAdapter extends RecyclerView.Adapter<PartnersAdapter.ViewHolder> {

    private List<Partner> list = new ArrayList<>();
    private final OnPartnerClickListener listener;

    public interface OnPartnerClickListener {
        void onClick(Partner partner);
    }

    public PartnersAdapter(OnPartnerClickListener listener) {
        this.listener = listener;
    }

    public void setList(List<Partner> list) {
        this.list = list;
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
        holder.tvName.setText(partner.name);
        holder.tvPhone.setText(partner.phone != null ? partner.phone : "-");
        holder.tvBalance.setText(String.format("%,.2f", partner.currentBalance));

        // تغيير الأيقونة حسب النوع
        if ("CUSTOMER".equals(partner.type)) {
            holder.ivIcon.setImageResource(R.drawable.ic_person);
        } else {
            holder.ivIcon.setImageResource(R.drawable.ic_local_shipping); // أيقونة مورد
        }

        holder.itemView.setOnClickListener(v -> listener.onClick(partner));
    }

    @Override
    public int getItemCount() { return list.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvPhone, tvBalance;
        ImageView ivIcon;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvPartnerName);
            tvPhone = itemView.findViewById(R.id.tvPhone);
            tvBalance = itemView.findViewById(R.id.tvBalance);
            ivIcon = itemView.findViewById(R.id.ivTypeIcon);
        }
    }
}