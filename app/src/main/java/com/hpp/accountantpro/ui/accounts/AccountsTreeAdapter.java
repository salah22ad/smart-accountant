package com.hpp.accountantpro.ui.accounts;

import android.content.Context;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class AccountsTreeAdapter extends RecyclerView.Adapter<AccountsTreeAdapter.ViewHolder> {

    private List<Account> sourceAccounts = new ArrayList<>();
    private final List<Account> displayedAccounts = new ArrayList<>();
    private final Set<String> collapsedParentIds = new HashSet<>();
    private String currentQuery = "";
    private boolean showBalances = true;
    private final Context context;
    private OnAccountClickListener clickListener;
    private OnAccountLongClickListener longClickListener;

    public interface OnAccountClickListener {
        void onAccountClick(Account account);
    }

    public interface OnAccountLongClickListener {
        void onAccountLongClick(Account account);
    }

    public AccountsTreeAdapter(Context context) {
        this.context = context;
    }

    public void setOnAccountClickListener(OnAccountClickListener listener) {
        this.clickListener = listener;
    }

    public void setOnAccountLongClickListener(OnAccountLongClickListener listener) {
        this.longClickListener = listener;
    }

    public void setShowBalances(boolean show) {
        this.showBalances = show;
        notifyDataSetChanged();
    }

    public void setAccounts(List<Account> accounts) {
        this.sourceAccounts = accounts != null ? accounts : new ArrayList<>();
        rebuildVisibleList();
    }

    private boolean hideZero;

    public void setHideZero(boolean hide) {
        hideZero=hide;
        rebuildVisibleList();
    }

    public void filter(String query) {
        this.currentQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        rebuildVisibleList();
    }

    public void toggleExpand(Account account) {
        if (account == null || account.isLeaf) return;
        if (collapsedParentIds.contains(account.id)) {
            collapsedParentIds.remove(account.id);
        } else {
            collapsedParentIds.add(account.id);
        }
        rebuildVisibleList();
    }

    private void rebuildVisibleList() {
        displayedAccounts.clear();
        Map<String, Account> byId = new HashMap<>();
        Set<String> parentIdsWithChildren = new HashSet<>();

        for (Account a : sourceAccounts) {
            byId.put(a.id, a);
            if (a.parentId != null) {
                parentIdsWithChildren.add(a.parentId);
            }
        }

        for (Account a : sourceAccounts) {
            if (hideZero && a.isLeaf && Math.abs(a.currentBalance)<0.005) continue;
            if (!currentQuery.isEmpty()) {
                boolean matchName = a.name != null && a.name.toLowerCase(Locale.ROOT).contains(currentQuery);
                boolean matchCode = a.code != null && a.code.toLowerCase(Locale.ROOT).contains(currentQuery);
                if (matchName || matchCode) {
                    displayedAccounts.add(a);
                }
                continue;
            }

            // إخفاء الحساب إذا كان أحد أسلافه مطوياً
            if (isAnyAncestorCollapsed(a, byId)) {
                continue;
            }
            displayedAccounts.add(a);
        }
        notifyDataSetChanged();
    }

    private boolean isAnyAncestorCollapsed(Account account, Map<String, Account> byId) {
        String pid = account.parentId;
        int guard = 0;
        while (pid != null && !pid.isEmpty() && guard < 12) {
            if (collapsedParentIds.contains(pid)) {
                return true;
            }
            Account parent = byId.get(pid);
            pid = parent != null ? parent.parentId : null;
            guard++;
        }
        return false;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_account_tree, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Account account = displayedAccounts.get(position);

        holder.tvName.setText(account.name);
        holder.tvCode.setText(account.code);

        if (showBalances) {
            if (account instanceof com.hpp.accountantpro.data.dao.AccountDao.LedgerRow) {
                var row=(com.hpp.accountantpro.data.dao.AccountDao.LedgerRow)account;
                String totals=row.debitSum==0 && row.creditSum==0 ? context.getString(R.string.ledger_inactive)
                    : context.getString(R.string.ledger_turnover,row.debitSum,row.creditSum);
                holder.tvCode.setText(account.code+"\n"+totals);
            }
            holder.tvBalance.setVisibility(View.VISIBLE);
            holder.tvBalance.setText(String.format(Locale.US, "%,.2f", account.currentBalance));
        } else {
            holder.tvBalance.setVisibility(View.GONE);
        }

        int indent = Math.max(0, (account.level - 1) * 24);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) holder.spaceIndent.getLayoutParams();
        params.width = (int) (indent * context.getResources().getDisplayMetrics().density);
        holder.spaceIndent.setLayoutParams(params);

        boolean isCollapsed = collapsedParentIds.contains(account.id);

        if (!account.isLeaf) {
            holder.tvName.setTypeface(null, Typeface.BOLD);
            holder.ivIcon.setImageResource(R.drawable.ic_folder);
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.icon_accounts));
            holder.layoutRow.setBackgroundColor(ContextCompat.getColor(context, R.color.table_header_bg));
            holder.ivExpand.setVisibility(View.VISIBLE);
            holder.ivExpand.setRotation(isCollapsed ? -90f : 0f);
        } else {
            holder.tvName.setTypeface(null, Typeface.NORMAL);
            holder.ivIcon.setImageResource(R.drawable.ic_assignment);
            holder.ivIcon.setColorFilter(ContextCompat.getColor(context, R.color.primary_color));
            holder.layoutRow.setBackgroundColor(ContextCompat.getColor(context, R.color.card_surface_bg));
            holder.ivExpand.setVisibility(View.INVISIBLE);
        }

        holder.layoutRow.setOnClickListener(v -> {
            if (!account.isLeaf) {
                toggleExpand(account);
            }
            if (clickListener != null) {
                clickListener.onAccountClick(account);
            }
        });

        holder.layoutRow.setOnLongClickListener(v -> {
            if (longClickListener != null) {
                longClickListener.onAccountLongClick(account);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() { return displayedAccounts.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvCode, tvBalance;
        ImageView ivIcon, ivExpand;
        View spaceIndent;
        LinearLayout layoutRow;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAccountName);
            tvCode = itemView.findViewById(R.id.tvAccountCode);
            tvBalance = itemView.findViewById(R.id.tvAccountBalance);
            ivIcon = itemView.findViewById(R.id.ivAccountIcon);
            ivExpand = itemView.findViewById(R.id.ivExpandCollapse);
            spaceIndent = itemView.findViewById(R.id.spaceIndent);
            layoutRow = itemView.findViewById(R.id.layout_account_row);
        }
    }
}
