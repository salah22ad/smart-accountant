package com.hpp.accountantpro.ui.reports;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.ShiftAccountingHelper;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.sync.*;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.*;

public class HandoverSheet extends ExpressiveBottomSheetDialogFragment {
    @Override protected int getContentLayoutRes() { return R.layout.sheet_daily_movements; }

    @Override protected void onSheetViewCreated(View v, Bundle state) {
        User u = SessionManager.getInstance(requireContext()).getCurrentUser();
        if (!ShiftSync.supervisor(u)) { dismiss(); return; }
        var db = AppDatabase.getDatabase(requireContext());
        ((TextView)v.findViewById(R.id.tv_picker_title)).setText("الورديات والتسليمات");
        LinearLayout items = v.findViewById(R.id.ll_picker_items);
        TextView empty = new TextView(requireContext());
        empty.setText(R.string.no_activities);
        ((LinearLayout)items.getParent()).addView(empty);
        boolean[] loaded={false,false};
        LinearLayout missing=new LinearLayout(requireContext());
        missing.setOrientation(LinearLayout.VERTICAL);
        ((LinearLayout)items.getParent()).addView(missing);
        Runnable refresh=()->empty.setVisibility(loaded[0] && loaded[1] && items.getChildCount()+missing.getChildCount()==0?View.VISIBLE:View.GONE);
        empty.setVisibility(View.GONE);
        db.shiftDao().getAllShifts().observe(getViewLifecycleOwner(), shifts -> {
            items.removeAllViews();
            for (CashShift s : shifts) {
                View card = getLayoutInflater().inflate(R.layout.item_report_card,items,false);
                items.addView(card);
                boolean pending = CashShift.STATUS_PENDING_HANDOVER.equals(s.status);
                String title = pending ? "اعتماد التسليم" : CashShift.STATUS_OPEN.equals(s.status) ? "مفتوحة" : "مغلقة";
                ((TextView)card.findViewById(R.id.tvReportTitle)).setText(s.userName + " · " + title);
                ((TextView)card.findViewById(R.id.tvReportDescription)).setText(s.shiftNumber + " · " +
                        UIHelper.formatSmartAmount(s.closedAt == null ? s.openingBalance : s.actualClosingBalance));
                ((TextView)card.findViewById(R.id.tvLastUpdated)).setText(s.isSynced ? "تمت المزامنة" : "بانتظار المزامنة");
                card.findViewById(R.id.layoutRecordCount).setVisibility(View.GONE);
                if (pending && !u.id.equals(s.userId)) card.setOnClickListener(x -> approve(db,s,u));
                else card.setOnClickListener(x -> JournalEntriesActivity.openShift(requireContext(),s.id,s.shiftNumber));
            }
            loaded[0]=true;
            refresh.run();
        });
        db.shiftDao().missingShiftEntries().observe(getViewLifecycleOwner(), entries -> {
            missing.removeAllViews();
            for (JournalEntry e:entries) {
                View card=getLayoutInflater().inflate(R.layout.item_report_card,missing,false);
                ((TextView)card.findViewById(R.id.tvReportTitle)).setText(e.description);
                ((TextView)card.findViewById(R.id.tvReportDescription)).setText(e.entryNumber+" · "+UIHelper.formatSmartAmount(e.totalDebit));
                ((TextView)card.findViewById(R.id.tvLastUpdated)).setText("بانتظار سجل الوردية");
                card.findViewById(R.id.layoutRecordCount).setVisibility(View.GONE);
                card.setOnClickListener(x -> JournalEntriesActivity.openShift(requireContext(),e.referenceId,e.entryNumber));
                missing.addView(card);
            }
            loaded[1]=true;
            refresh.run();
        });
        LinearLayout decisions=new LinearLayout(requireContext());
        decisions.setOrientation(LinearLayout.VERTICAL);
        ((LinearLayout)items.getParent()).addView(decisions);
        db.shiftDao().shortages().observe(getViewLifecycleOwner(), entries -> {
            decisions.removeAllViews();
            for (JournalEntry e:entries) {
                var button=new com.google.android.material.button.MaterialButton(requireContext());
                button.setText("مراجعة العجز · "+e.entryNumber+" · "+UIHelper.formatSmartAmount(e.totalDebit));
                button.setOnClickListener(x -> review(db,e));
                decisions.addView(button);
            }
        });
        SyncManager.triggerSync(requireContext());
    }

    private void review(AppDatabase db,JournalEntry entry) {
        var ctx=requireContext().getApplicationContext();
        android.content.DialogInterface.OnClickListener choose=(dialog,which)-> {
            boolean expense=which==android.content.DialogInterface.BUTTON_POSITIVE;
            AppExecutors.get().io().execute(()->{
                String message;
                try {
                    com.hpp.accountantpro.accounting.PayrollSourceGuard.check(ctx,entry);
                    ShiftAccountingHelper.transferShortage(db,SessionManager.getInstance(ctx).getCurrentUser(),entry.id,expense);
                    SyncManager.triggerSync(ctx);
                    message="تم ترحيل قيد التحويل";
                } catch (IllegalStateException e) { message=e.getMessage(); }
                catch (RuntimeException e) { message="تعذر ترحيل التحويل"; }
                String result=message;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    Toast.makeText(ctx,result,Toast.LENGTH_LONG).show());
            });
        };
        new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title("مراجعة العجز · "+UIHelper.formatSmartAmount(entry.totalDebit))
            .setMessage(entry.description+"\nينشئ التحويل قيداً مقابلاً مرة واحدة مع حفظ القيد الأصلي.")
            .setPositiveButton("إلى عجز الصندوق",choose).setNegativeButton("إلى ذمة الموظف",choose)
            .setNeutralButton("إبقاء القيد",null).show();
    }

    private void approve(AppDatabase db,CashShift s,User u) {
        var ctx = requireContext().getApplicationContext();
        var input = new com.google.android.material.textfield.TextInputEditText(requireContext());
        input.setInputType(8194);
        input.setHint("المبلغ المستلم فعليًا");
        new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title("استلام · " + s.userName)
                .setMessage("تحت التسليم " + UIHelper.formatSmartAmount(s.transitAmount))
                .setView(input).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton("اعتماد",(dialog,which) -> {
                    double value = NumericInputHelper.parseDouble(String.valueOf(input.getText()),-1);
                    if (!Double.isFinite(value) || value < 0) {
                        Toast.makeText(ctx,R.string.err_invalid_amount,Toast.LENGTH_LONG).show();
                        return;
                    }
                    AppExecutors.get().io().execute(() -> {
                        try {
                            ShiftSync.claim(ctx,s);
                            ShiftAccountingHelper.approveShiftHandoverSync(db,s,u,value);
                            SyncManager.triggerSync(ctx);
                        } catch (Exception ex) {
                            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                                    Toast.makeText(ctx,"لم يتم الاعتماد. تحقق من الاتصال والحسابات وحالة التسليم",Toast.LENGTH_LONG).show());
                        }
                    });
                }).show();
    }
}
