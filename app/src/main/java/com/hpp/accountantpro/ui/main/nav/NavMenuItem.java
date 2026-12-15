package com.hpp.accountantpro.ui.main.nav;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import java.util.ArrayList;
import java.util.List;

public class NavMenuItem {
    public String title;
    @DrawableRes public int iconRes;
    @ColorRes public int iconTintRes;
    @ColorRes public int iconBgRes;
    public boolean isGroup;
    public boolean isExpanded;
    public List<NavMenuItem> children;
    public String actionId;

    public NavMenuItem(String title, @DrawableRes int iconRes) {
        this(title, iconRes, 0, 0, title);
    }

    public NavMenuItem(String title, @DrawableRes int iconRes, @ColorRes int iconTintRes) {
        this(title, iconRes, iconTintRes, 0, title);
    }

    public NavMenuItem(String title, @DrawableRes int iconRes, @ColorRes int iconTintRes, String actionId) {
        this(title, iconRes, iconTintRes, 0, actionId);
    }

    public NavMenuItem(String title, @DrawableRes int iconRes, @ColorRes int iconTintRes, @ColorRes int iconBgRes) {
        this(title, iconRes, iconTintRes, iconBgRes, title);
    }

    public NavMenuItem(String title, @DrawableRes int iconRes, @ColorRes int iconTintRes, @ColorRes int iconBgRes, String actionId) {
        this.title = title;
        this.iconRes = iconRes;
        this.iconTintRes = iconTintRes;
        this.iconBgRes = iconBgRes;
        this.isGroup = true;
        this.isExpanded = false;
        this.children = new ArrayList<>();
        this.actionId = actionId;
    }

    public NavMenuItem(String title, String actionId) {
        this.title = title;
        this.actionId = actionId;
        this.isGroup = false;
        this.iconRes = 0;
        this.iconTintRes = 0;
        this.iconBgRes = 0;
        this.children = new ArrayList<>();
    }
}
