package com.hpp.accountantpro.ui.reports;

public class ReportItem {
    public String title;
    public String description;
    public int iconRes;
    public String reportType; // معرف التقرير (مثلاً SALES_BY_CUSTOMER)

    public ReportItem(String title, String description, int iconRes, String reportType) {
        this.title = title;
        this.description = description;
        this.iconRes = iconRes;
        this.reportType = reportType;
    }
}