package com.hpp.accountantpro.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UsageLimitExceededException;
import com.hpp.accountantpro.utils.UsageLimitGuard;

/**
 * Phase 5: شاشة تشخيص واختبار حراس الحدود.
 * تولّد سندات قبض/صرف وقيود يدوية فقط (دوال DAO مؤكدة) لرفع العدّاد واختبار المنع.
 * الوصول: ضغط مطول على زر تبديل الثيم في الشاشة الرئيسية.
 */
public class DiagnosticBottomSheet extends BottomSheetDialogFragment {

    public static DiagnosticBottomSheet newInstance() { return new DiagnosticBottomSheet(); }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_diagnostic, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        if (!isDebuggable(requireContext())) { dismissAllowingStateLoss(); return; }
        TextView tvStatus = v.findViewById(R.id.tvDiagnosticStatus);
        Button btnRefresh = v.findViewById(R.id.btnRefreshStatus);
        Button btnGuest = v.findViewById(R.id.btnTestGuestLimit);
        Button btnFree = v.findViewById(R.id.btnTestFreeCompanyLimit);
        Button btnEmp = v.findViewById(R.id.btnTestEmployeeRoleLimit);
        Button btnReceipts = v.findViewById(R.id.btnGenerateTestInvoices);
        Button btnPayments = v.findViewById(R.id.btnGenerateTestVouchers);
        Button btnJournals = v.findViewById(R.id.btnGenerateTestJournals);
        Button btnClear = v.findViewById(R.id.btnClearTestData);
        Button btnUpgrade = v.findViewById(R.id.btnSimulateUpgrade);

        btnReceipts.setText("+50 قبض");
        btnPayments.setText("+50 صرف");
        btnJournals.setText("+50 قيد يدوي");
        btnUpgrade.setText("⬆️ محاكاة الترقية (موثق مجاني)");
        refreshStatus(tvStatus);

        btnRefresh.setOnClickListener(x -> refreshStatus(tvStatus));

        btnGuest.setOnClickListener(x -> {
            PrefsManager.getInstance(requireContext()).saveString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
            try {
                UsageLimitGuard.checkOperationLimit(requireContext());
                Toast.makeText(requireContext(), "لم يُبلَغ الحد بعد (ضيف)", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
            refreshStatus(tvStatus);
        });

        btnFree.setOnClickListener(x -> {
            PrefsManager prefs = PrefsManager.getInstance(requireContext());
            prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMAIL");
            prefs.saveString(PrefsManager.KEY_PLAN_TYPE, "FREE");
            try {
                UsageLimitGuard.checkOperationLimit(requireContext());
                Toast.makeText(requireContext(), "لم يُبلَغ الحد بعد (مجاني)", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
            refreshStatus(tvStatus);
        });

        btnEmp.setOnClickListener(x -> {
            try {
                UsageLimitGuard.checkEmployeeRoleLimit(requireContext(), "CASHIER");
                Toast.makeText(requireContext(), "يمكن إضافة كاشير", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
        });

        btnReceipts.setOnClickListener(x -> generateVouchers("RECEIPT", 50, tvStatus));
        btnPayments.setOnClickListener(x -> generateVouchers("PAYMENT", 50, tvStatus));
        btnJournals.setOnClickListener(x -> generateJournals(50, tvStatus));

        btnClear.setOnClickListener(x -> AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext().getApplicationContext());
            db.runInTransaction(() -> {
                db.invoiceDao().deleteAllInvoicesSync();
                db.voucherDao().deleteAllVouchersSync();
                db.journalDao().deleteAllJournalsSync();
            });
            PrefsManager.getInstance(requireContext()).saveInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
            if (!isAdded() || getActivity() == null) return;
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "تم مسح بيانات الاختبار", Toast.LENGTH_SHORT).show();
                refreshStatus(tvStatus);
            });
        }));

        btnUpgrade.setOnClickListener(x -> {
            PrefsManager prefs = PrefsManager.getInstance(requireContext());
            prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMAIL");
            prefs.saveString(PrefsManager.KEY_PLAN_TYPE, "FREE");
            Toast.makeText(requireContext(), "تمت محاكاة حساب موثق مجاني (بدون تغيير الشركة)", Toast.LENGTH_LONG).show();
            refreshStatus(tvStatus);
        });
    }

    private void refreshStatus(TextView tv) {
        if (!isAdded() || tv == null) return;
        renderStatus(tv);
        com.hpp.accountantpro.utils.UsageLimitGuard.recomputeLocalCountsAsync(
                requireContext().getApplicationContext(), () -> renderStatus(tv));
    }

    private void renderStatus(TextView tv) {
        if (!isAdded() || tv == null) return;
        PrefsManager prefs = PrefsManager.getInstance(requireContext());
        int local = UsageLimitGuard.countLocalOperations(requireContext());
        int cached = prefs.getInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
        StringBuilder sb = new StringBuilder();
        sb.append("authType=").append(prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST")).append('\n');
        sb.append("planType=").append(prefs.getString(PrefsManager.KEY_PLAN_TYPE, "FREE")).append('\n');
        sb.append("companyId=").append(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "-")).append('\n');
        sb.append("localOps(Room)=").append(local).append('\n');
        sb.append("cachedOps(Prefs)=").append(cached).append('\n');
        sb.append("guestLimit=1000  freeLimit=2000\n\n");
        for (String role : new String[]{"CASHIER","SALES_REP","STORE_KEEPER","ACCOUNTANT","AUDITOR"}) {
            sb.append(role).append(": ").append(UsageLimitGuard.getLocalEmployeeCount(requireContext(), role)).append(" / 1\n");
        }
        tv.setText(sb.toString());
    }

    private void generateVouchers(String type, int count, TextView tvStatus) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext().getApplicationContext());
            long now = System.currentTimeMillis();
            db.runInTransaction(() -> {
                for (int i = 0; i < count; i++) {
                    Voucher v = new Voucher();
                    v.voucherNumber = "TEST-" + type + "-" + now + "-" + i;
                    v.type = type;
                    v.amount = 10.0;
                    v.date = now;
                    v.description = "اختبار حدود الاستخدام";
                    v.createdAt = now;
                    v.updatedAt = now;
                    v.isSynced = true; // countPostedVouchersSync يشترط is_synced=1
                    db.voucherDao().insert(v);
                }
            });
            if (!isAdded() || getActivity() == null) return;
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "تم إنشاء " + count + " سند " + type, Toast.LENGTH_SHORT).show();
                refreshStatus(tvStatus);
            });
        });
    }

    private void generateJournals(int count, TextView tvStatus) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext().getApplicationContext());
            long now = System.currentTimeMillis();
            db.runInTransaction(() -> {
                for (int i = 0; i < count; i++) {
                    JournalEntry j = new JournalEntry();
                    j.entryNumber = "TEST-JRN-" + now + "-" + i;
                    j.referenceType = "MANUAL"; // ليُحتسب ضمن القيود اليدوية
                    j.description = "قيد اختباري للحدود";
                    j.totalDebit = 10.0;
                    j.totalCredit = 10.0;
                    j.status = "POSTED";
                    j.entryDate = now;
                    j.createdAt = now;
                    j.updatedAt = now;
                    j.isSynced = false;
                    db.journalDao().insertEntry(j);
                }
            });
            if (!isAdded() || getActivity() == null) return;
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "تم إنشاء " + count + " قيد يدوي", Toast.LENGTH_SHORT).show();
                refreshStatus(tvStatus);
            });
        });
    }

    /** true فقط في بنايات debug (بديل آمن عن BuildConfig غير المولّد). */
    public static boolean isDebuggable(android.content.Context c) {
        return c != null && (c.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }
}
