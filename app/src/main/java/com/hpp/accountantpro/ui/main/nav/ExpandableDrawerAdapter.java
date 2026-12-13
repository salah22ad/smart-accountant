package com.hpp.accountantpro.ui.main.nav;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.hpp.accountantpro.R;
import java.util.ArrayList;
import java.util.List;

public class ExpandableDrawerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_GROUP = 1;
    private static final int TYPE_CHILD = 2;

    private final List<NavMenuItem> visibleItems;
    private final Context context;
    private final OnItemClickListener listener;

    public interface OnItemClickListener {
        void onChildClick(NavMenuItem item);
    }

    public ExpandableDrawerAdapter(Context context, List<NavMenuItem> groups, OnItemClickListener listener) {
        this.context = context;
        this.listener = listener;
        this.visibleItems = new ArrayList<>(groups);
    }

    @Override
    public int getItemViewType(int position) {
        return visibleItems.get(position).isGroup ? TYPE_GROUP : TYPE_CHILD;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_GROUP) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_drawer_group, parent, false);
            return new GroupViewHolder(view);
        } else {
            View view = LayoutInflater.from(context).inflate(R.layout.item_drawer_child, parent, false);
            return new ChildViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        NavMenuItem item = visibleItems.get(position);

        if (getItemViewType(position) == TYPE_GROUP) {
            GroupViewHolder groupHolder = (GroupViewHolder) holder;
            groupHolder.tvTitle.setText(item.title);
            if (item.iconRes != 0) {
                groupHolder.ivIcon.setImageResource(item.iconRes);
                if (item.iconTintRes != 0) {
                    groupHolder.ivIcon.setColorFilter(ContextCompat.getColor(context, item.iconTintRes));
                } else {
                    groupHolder.ivIcon.clearColorFilter();
                }
            }

            if (item.children == null || item.children.isEmpty()) {
                groupHolder.ivArrow.setVisibility(View.GONE);
                groupHolder.itemView.setOnClickListener(v -> listener.onChildClick(item));
            } else {
                groupHolder.ivArrow.setVisibility(View.VISIBLE);
                groupHolder.ivArrow.setRotation(item.isExpanded ? 90f : 0f);
                groupHolder.itemView.setOnClickListener(v -> {
                    int pos = groupHolder.getBindingAdapterPosition();
                    if (pos != RecyclerView.NO_POSITION) {
                        toggleGroup(pos, item);
                    }
                });
            }
        } else {
            ChildViewHolder childHolder = (ChildViewHolder) holder;
            childHolder.tvTitle.setText(item.title);
            childHolder.itemView.setOnClickListener(v -> listener.onChildClick(item));
        }
    }

    private void toggleGroup(int position, NavMenuItem group) {
        if (group.children == null || group.children.isEmpty()) return;

        if (group.isExpanded) {
            visibleItems.removeAll(group.children);
            group.isExpanded = false;
            notifyItemRangeRemoved(position + 1, group.children.size());
        } else {
            visibleItems.addAll(position + 1, group.children);
            group.isExpanded = true;
            notifyItemRangeInserted(position + 1, group.children.size());
        }
        notifyItemChanged(position);
    }

    @Override
    public int getItemCount() {
        return visibleItems.size();
    }

    static class GroupViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle;
        ImageView ivIcon, ivArrow;

        public GroupViewHolder(View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvGroupTitle);
            ivIcon = itemView.findViewById(R.id.ivGroupIcon);
            ivArrow = itemView.findViewById(R.id.ivExpandArrow);
        }
    }

    static class ChildViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle;

        public ChildViewHolder(View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvChildTitle);
        }
    }
}
