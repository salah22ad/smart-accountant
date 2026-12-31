package com.hpp.accountantpro.ui.common;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.onboarding.GuidedTourBottomSheet;

public class ScreenHelpBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_SCREEN_KEY = "arg_screen_key";
    private static final String ARG_SCREEN_TITLE = "arg_screen_title";

    public static ScreenHelpBottomSheet newInstance(@NonNull String screenKey, @NonNull String screenTitle) {
        ScreenHelpBottomSheet sheet = new ScreenHelpBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_SCREEN_KEY, screenKey);
        args.putString(ARG_SCREEN_TITLE, screenTitle);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_screen_help;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        String screenKey = args.getString(ARG_SCREEN_KEY, "");
        String screenTitle = args.getString(ARG_SCREEN_TITLE, screenKey);

        TextView tvScreenLabel = v.findViewById(R.id.tvHelpScreenLabel);
        TextView tvMessage = v.findViewById(R.id.tvHelpMessage);
        TextView tvScreenKey = v.findViewById(R.id.tvHelpScreenKey);

        tvScreenLabel.setText(screenTitle);
        String topic = screenKey;
        if ("OperationalDetailActivity".equals(topic)) {
            String type = requireActivity().getIntent().getStringExtra("type");
            if (type != null) topic = type;
        }
        int steps;
        switch (topic) {
            case "MainActivity": steps = R.string.steps_MainActivity; break;
            case "SalesActivity": steps = R.string.steps_SalesActivity; break;
            case "Quotation": steps = R.string.steps_Quotation; break;
            case "PurchasesActivity": steps = R.string.steps_PurchasesActivity; break;
            case "ProductListActivity": steps = R.string.steps_ProductListActivity; break;
            case "AddProductActivity": steps = R.string.steps_AddProductActivity; break;
            case "BarcodePrintActivity": steps = R.string.steps_BarcodePrintActivity; break;
            case "PartnersListActivity": steps = R.string.steps_PartnersListActivity; break;
            case "AddPartnerActivity": steps = R.string.steps_AddPartnerActivity; break;
            case "LoginActivity": steps = R.string.steps_LoginActivity; break;
            case "WelcomeActivity": steps = R.string.steps_WelcomeActivity; break;
            case "AllMovementsActivity": steps = R.string.steps_AllMovementsActivity; break;
            case "VoucherActivity": steps = R.string.steps_VoucherActivity; break;
            case "AccountsActivity": steps = R.string.steps_AccountsActivity; break;
            case "ReportsActivity": steps = R.string.steps_ReportsActivity; break;
            case "JournalEntriesActivity": steps = R.string.steps_JournalEntriesActivity; break;
            case "AccountStatementActivity": steps = R.string.steps_AccountStatementActivity; break;
            case "SettingsActivity": steps = R.string.steps_SettingsActivity; break;
            case "ShopProfileActivity": steps = R.string.steps_ShopProfileActivity; break;
            case "InvoiceSettingsActivity": steps = R.string.steps_InvoiceSettingsActivity; break;
            case "PrintSettingsActivity": steps = R.string.steps_PrintSettingsActivity; break;
            case "UsersActivity": steps = R.string.steps_UsersActivity; break;
            case "EmployeesActivity": steps = R.string.steps_EmployeesActivity; break;
            case "ActivationActivity": steps = R.string.steps_ActivationActivity; break;
            case "FinancialReportsActivity": steps = R.string.steps_FinancialReportsActivity; break;
            case "StockCardActivity": steps = R.string.steps_StockCardActivity; break;
            case "ExecutiveFinancialReportActivity": steps = R.string.steps_ExecutiveFinancialReportActivity; break;
            case "ExecutiveStatementActivity": steps = R.string.steps_ExecutiveStatementActivity; break;
            case "OperationalDetailActivity": steps = R.string.steps_OperationalDetailActivity; break;
            case "LOCK_HISTORY": steps = R.string.lock_help; break;
            case "ASSISTANT": steps=R.string.ask_help; break;
            case "PARTNER_IMPORT": steps = R.string.pi_help; break;
            case "IMPORT": steps = R.string.imp_help; break;
            case "BANK": steps = R.string.bank_help; break;
            case "AGING": steps = R.string.steps_AGING; break;
            case "LOTS": steps = R.string.steps_LOTS; break;
            case "SEARCH": steps = R.string.steps_SEARCH; break;
            case "SYNC": steps = R.string.steps_SYNC; break;
            case "DEVICES": steps = R.string.steps_DEVICES; break;
            case "APPROVALS": steps = R.string.steps_APPROVALS; break;
            case "REVIEW": steps = R.string.steps_REVIEW; break;
            case "QUOTES": steps = R.string.steps_QUOTES; break;
            case "METRICS": steps = R.string.steps_METRICS; break;
            case "PROFIT_CHANGE": steps = R.string.steps_PROFIT_CHANGE; break;
            case "COUNT_SHEET": steps = R.string.steps_COUNT_SHEET; break;
            case "STAFF_HISTORY": steps = R.string.steps_STAFF_HISTORY; break;
            case "ASSETS": steps = R.string.steps_ASSETS; break;
            case "CENTERS": steps = R.string.steps_CENTERS; break;
            case "INSTALLMENTS": steps = R.string.steps_INSTALLMENTS; break;
            case "FORECAST": steps = R.string.steps_FORECAST; break;
            case "REORDER": steps = R.string.steps_REORDER; break;
            case "IDLE_STOCK": steps = R.string.steps_IDLE_STOCK; break;
            case "PAYROLL": steps = R.string.steps_PAYROLL; break;
            case "COMMISSION": steps = R.string.steps_COMMISSION; break;
            case "TOP": steps = R.string.steps_TOP; break;
            case "STAFF": steps = R.string.steps_STAFF; break;
            default: steps = R.string.steps_OperationalDetailActivity;
        }
        tvMessage.setText(steps);
        tvScreenKey.setVisibility(View.GONE);
        TextView extra = v.findViewById(R.id.helpExpense);
        if ("MainActivity".equals(screenKey)) {
            link(tvScreenKey, screenKey, R.string.guide_home);
            link(extra, "QuickExpense", R.string.guide_expense);
            link(v.findViewById(R.id.helpVoucher), "QuickVoucher", R.string.guide_voucher);
        } else if ("PurchasesActivity".equals(screenKey)) {
            link(tvScreenKey, "PurchasesActivity", R.string.guide_purchase);
        } else if ("ProductListActivity".equals(screenKey) || "AddProductActivity".equals(screenKey)) {
            link(tvScreenKey, "AddProductActivity", R.string.guide_product);
        } else if ("SalesActivity".equals(screenKey) || "Quotation".equals(screenKey)) {
            link(tvScreenKey, screenKey, "Quotation".equals(screenKey) ? R.string.guide_quote : R.string.guide_sale);
        }
        switch(topic){
            case "AddPartnerActivity": case "PartnersListActivity": practice(tvScreenKey,"Partners",screenTitle); break;
            case "AccountsActivity": practice(tvScreenKey,"Accounts",screenTitle); break;
            case "VoucherActivity": practice(tvScreenKey,"Voucher",screenTitle); break;
            case "UsersActivity": practice(tvScreenKey,"Users",screenTitle); break;
            case "SalesActivity": case "PurchasesActivity": practice(extra,"Returns",getString(R.string.practice_returns)); break;
            case "WelcomeActivity": case "SettingsActivity": case "ShopProfileActivity": practice(tvScreenKey,"Setup",getString(R.string.practice_setup)); break;
            case "ReportsActivity": case "FinancialReportsActivity": case "ExecutiveFinancialReportActivity":
                practice(tvScreenKey,"Reports",screenTitle);
                practice(extra,"Shifts",getString(R.string.guide_shifts)); break;
            case "COUNT_SHEET": practice(tvScreenKey,"Stock",screenTitle); break;
            case "PrintSettingsActivity": practice(tvScreenKey,"Print",screenTitle); break;
            case "PAYROLL": practice(tvScreenKey,"Payroll",screenTitle); break;
            case "ASSETS": practice(tvScreenKey,"Assets",screenTitle); break;
            case "CENTERS": practice(tvScreenKey,"Centers",screenTitle); break;
        }
        web(v.findViewById(R.id.helpManual),getString(R.string.help_manual),manualPath(requireContext()));
        if (tvScreenKey.getVisibility() == View.VISIBLE)
            tvMessage.append("\n\n" + getString(R.string.guide_more));

        v.findViewById(R.id.btnReplayGuidedTour).setOnClickListener(btn -> {
            dismiss();
            if (getActivity() != null && !getActivity().isFinishing()) {
                GuidedTourBottomSheet.newInstance()
                        .show(getActivity().getSupportFragmentManager(), "sheet_guided_tour_replay");
            }
        });

        v.findViewById(R.id.btnCloseHelp).setOnClickListener(btn -> dismiss());
    }

    private void link(TextView view, String page, int title) {
        web(view,getString(R.string.guide_link,getString(title)),language()+"/"+page+".html");
    }

    private String language(){
        return "ar".equals(getResources().getConfiguration().getLocales().get(0).getLanguage())?"ar":"en";
    }

    private void practice(TextView view,String key,String label){
        web(view,getString(R.string.practice_link,label),"practice.html?lang="+language()+"&topic="+key);
    }

    private void web(TextView view,String label,String path){
        view.setVisibility(View.VISIBLE);
        view.setText(label);
        view.setPaintFlags(view.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        view.setOnClickListener(button -> openWeb(button.getContext(), path));
    }

    private static String manualPath(android.content.Context context) {
        String locale = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return "?lang=" + ("ar".equals(locale) ? "ar" : "en");
    }

    public static void openManual(android.content.Context context) {
        openWeb(context, manualPath(context));
    }

    private static void openWeb(android.content.Context context, String path) {
        android.net.Uri url = android.net.Uri.parse("https://safi-hpp.web.app/help/" + path);
        try {
            context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, url)
                    .addCategory(android.content.Intent.CATEGORY_BROWSABLE));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            android.widget.Toast.makeText(context, R.string.guide_error, android.widget.Toast.LENGTH_SHORT).show();
        }
    }
}
