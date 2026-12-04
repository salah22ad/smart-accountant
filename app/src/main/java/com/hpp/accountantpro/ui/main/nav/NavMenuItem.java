package com.hpp.accountantpro.ui.main.nav;
import java.util.ArrayList;
import java.util.List;

public class NavMenuItem {
    public String title;
    public int iconRes;
    public boolean isGroup;
    public boolean isExpanded;
    public List<NavMenuItem> children;
    public String actionId;

    public NavMenuItem(String title, int iconRes) {
        this.title = title;
        this.iconRes = iconRes;
        this.isGroup = true;
        this.isExpanded = false;
        this.children = new ArrayList<>();
        this.actionId = title; // Default ID
    }

    public NavMenuItem(String title, String actionId) {
        this.title = title;
        this.actionId = actionId;
        this.isGroup = false;
        this.iconRes = 0;
    }
}