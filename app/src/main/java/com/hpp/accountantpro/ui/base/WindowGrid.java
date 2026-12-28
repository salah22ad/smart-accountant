package com.hpp.accountantpro.ui.base;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/** Use the actual available width, including in split screen and in sheets. */
public final class WindowGrid {
    private WindowGrid() {}

    public static void install(RecyclerView list, int minDp, int max) {
        list.setLayoutManager(manager(list, minDp, max));
    }

    public static GridLayoutManager manager(RecyclerView list, int minDp, int max) {
        return new GridLayoutManager(list.getContext(), 1) {
            @Override public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
                var resources = list.getResources();
                float scale = resources.getConfiguration().fontScale;
                int dp = (int)((getWidth()-getPaddingLeft()-getPaddingRight())
                        / resources.getDisplayMetrics().density);
                int columns = spans(dp, minDp, max, scale);
                if (!state.isPreLayout() && columns != getSpanCount()) setSpanCount(columns);
                super.onLayoutChildren(recycler, state);
            }
        };
    }

    static int spans(int dp, int minDp, int max, float fontScale) {
        return Math.max(1, Math.min(max, (int)(dp / (minDp * Math.max(1f, fontScale)))));
    }
}
