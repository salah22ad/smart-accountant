package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;

/**
 * مدير التلميحات والتعليمات الإرشادية الموحّد (المرحلة F.5):
 * 1) يوحّد حجم خط العنوان العائم (12sp) وحجم نص التعليمات الداخلي (12.5sp) في جميع حقول TextInputLayout.
 * 2) يضع تعليمات وأمثلة توضيحية (مثال: ...) كـ placeholderText داخل الحقول الفارغة وتختفي تلقائياً عند بدء الكتابة.
 */
public final class InputHintHelper {

    private InputHintHelper() {}

    public static void applyToViewTree(@NonNull Context context, @Nullable View root) {
        if (root == null) return;
        if (root instanceof TextInputLayout) {
            enhanceTextInputLayout(context, (TextInputLayout) root);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    applyToViewTree(context, child);
                }
            }
        }
    }

    private static void enhanceTextInputLayout(@NonNull Context context, @NonNull TextInputLayout til) {
        if (Boolean.TRUE.equals(til.getTag(R.id.tag_hint_enhanced))) {
            return;
        }
        til.setTag(R.id.tag_hint_enhanced, Boolean.TRUE);

        // توحيد أحجام الخطوط للعنوان العائم والتعليمات الداخلية
        try {
            til.setHintTextAppearance(R.style.TextAppearance_AccountantPro_Hint);
            til.setPlaceholderTextAppearance(R.style.TextAppearance_AccountantPro_Placeholder);
        } catch (Throwable ignored) {}

        EditText et = til.getEditText();
        if (et == null) return;

        // عدم الكتابة فوق placeholder مخصص إن وُجد
        CharSequence existingPh = til.getPlaceholderText();
        if (existingPh != null && existingPh.length() > 0) {
            return;
        }

        // عدم تفعيل placeholder على الحقول التي تعطّل الـ hint عمداً (مثل شريط البحث)
        if (!til.isHintEnabled()) {
            return;
        }

        String fieldIdName = resolveEntryName(et);
        if (fieldIdName == null) return;

        int phRes = resolvePlaceholderRes(context.getClass().getSimpleName(), fieldIdName);
        if (phRes != 0) {
            til.setPlaceholderText(context.getString(phRes));
            try {
                // إبقاء العنوان الصغير على الإطار وإظهار مثال التعليمات داخل الحقل حتى يبدأ المستخدم بالكتابة
                til.setExpandedHintEnabled(false);
            } catch (Throwable ignored) {}
        }
    }

    private static int resolvePlaceholderRes(@NonNull String screenName, @NonNull String id) {
        switch (id) {
            case "etName":
                if (screenName.contains("Product")) return R.string.ph_product_name;
                if (screenName.contains("Partner")) return R.string.ph_partner_name;
                return 0;
            case "etBarcode":
                return R.string.ph_barcode;
            case "etSellPrice":
                return R.string.ph_sell_price;
            case "etCostPrice":
                return R.string.ph_cost_price;
            case "etWholesalePrice":
                return R.string.ph_wholesale_price;
            case "etOpeningStock":
                return R.string.ph_opening_stock;
            case "etMinStock":
                return R.string.ph_min_stock;
            case "etUnitRowFactor":
                return R.string.ph_unit_factor;
            case "etUnitRowSellPrice":
                return R.string.ph_unit_sell_price;
            case "etUnitRowBarcode":
                return R.string.ph_unit_barcode;
            case "etFullName":
            case "etEmpFullName":
                return R.string.ph_full_name;
            case "etPhone":
            case "etEmpPhone":
                return R.string.ph_phone;
            case "etEmail":
            case "etEmpEmail":
                return R.string.ph_email;
            case "etPassword":
                return R.string.ph_password;
            case "etJobDescription":
            case "etEmpJobDesc":
                return R.string.ph_job_description;
            case "etEmpJobTitle":
                return R.string.ph_job_title;
            case "etEmpBaseSalary":
                return R.string.ph_base_salary;
            case "etMaxDiscount":
                return R.string.ph_max_discount;
            case "etCurName":
                return R.string.ph_currency_name;
            case "etCurCode":
                return R.string.ph_currency_code;
            case "etCurSymbol":
                return R.string.ph_currency_symbol;
            case "actCurSubunit":
                return R.string.ph_currency_subunit;
            case "etCurRate":
                return R.string.ph_currency_rate;
            case "etAmount":
            case "etForeignAmount":
            case "etPaidAmount":
                return R.string.ph_amount;
            case "etExchangeRate":
                return R.string.ph_exchange_rate;
            case "etDescription":
            case "etNote":
                return R.string.ph_description;
            case "et_account_name":
                return R.string.ph_account_name;
            case "et_opening_balance":
                return R.string.ph_opening_balance;
            case "etNameAr":
                return R.string.ph_shop_name_ar;
            case "etNameEn":
                return R.string.ph_shop_name_en;
            case "etAddress":
                return R.string.ph_address;
            case "etTaxNumber":
                return R.string.ph_tax_number;
            case "etCrNumber":
                return R.string.ph_cr_number;
            case "etFooterMsg":
                return R.string.ph_footer_msg;
            case "etExpiryDate":
                return R.string.ph_expiry_date;
            case "etUsername":
                if (screenName.contains("Login")) return R.string.ph_login_identifier;
                return 0;
            default:
                return 0;
        }
    }

    @Nullable
    private static String resolveEntryName(@NonNull View view) {
        int id = view.getId();
        if (id == View.NO_ID) return null;
        try {
            return view.getResources().getResourceEntryName(id);
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }
}
