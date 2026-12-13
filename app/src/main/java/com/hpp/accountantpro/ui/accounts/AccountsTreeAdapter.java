package com.hpp.accountantpro.ui.accounts;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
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
import com.hpp.accountantpro.data.entities.Account;
import java.util.ArrayList;
import java.util.List;

public class AccountsTreeAdapter extends RecyclerView.Adapter<AccountsTreeAdapter.ViewHolder> {

    private List<Account> accountsList = new ArrayList<>();
    private final Context context;

    public AccountsTreeAdapter(Context context) {
        this.context = context;
    }

    public void setAccounts(List<Account> accounts) {
        this.accountsList = accounts;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_account_tree, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Account account = accountsList.get(position);

        holder.tvName.setText(account.name);
        holder.tvCode.setText(account.code);
        holder.tvBalance.setText(String.format("%,.2f", account.currentBalance));

        // 1. عمل الإزاحة (Indentation) بناءً على المستوى
        // المستوى 1 (الأصول) = 0dp، المستوى 2 = 16dp، وهكذا
        int indent = (account.level - 1) * 32;
        // نطبق الإزاحة على الـ Layout الداخلي أو الـ SpaceIndent
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) holder.spaceIndent.getLayoutParams();
        params.width = (int) (indent * context.getResources().getDisplayMetrics().density);
        holder.spaceIndent.setLayoutParams(params);

        // 2. تنسيق الألوان والأيقونات
        if (!account.isLeaf) {
            // حساب رئيسي
            holder.tvName.setTypeface(null, Typeface.BOLD);
            holder.ivIcon.setImageResource(R.drawable.ic_folder);
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.icon_accounts));
            holder.layoutRow.setBackgroundColor(ContextCompat.getColor(context, R.color.table_header_bg));
        } else {
            // حساب فرعي
            holder.tvName.setTypeface(null, Typeface.NORMAL);
            holder.ivIcon.setImageResource(R.drawable.ic_assignment);
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.primary_color));
            holder.layoutRow.setBackgroundColor(ContextCompat.getColor(context, R.color.card_surface_bg));
        }
    }

    @Override
    public int getItemCount() { return accountsList.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvCode, tvBalance;
        ImageView ivIcon;
        View spaceIndent;
        LinearLayout layoutRow;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAccountName);
            tvCode = itemView.findViewById(R.id.tvAccountCode);
            tvBalance = itemView.findViewById(R.id.tvAccountBalance);
            ivIcon = itemView.findViewById(R.id.ivAccountIcon);
            spaceIndent = itemView.findViewById(R.id.spaceIndent);
            layoutRow = itemView.findViewById(R.id.layout_account_row);
        }
    }
}