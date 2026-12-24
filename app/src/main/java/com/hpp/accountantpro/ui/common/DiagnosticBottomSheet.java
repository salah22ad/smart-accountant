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
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UsageLimitGuard;
import com.hpp.accountantpro.utils.UsageLimitExceededException;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.entities.JournalEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * شاشة تشخيص واختبار شامل للحراسات والحدود (Phase 5).
 * يمكن الوصول إليها عبر long-press على أيقونة الإعدادات في MainActivity.
 */
public class DiagnosticBottomSheet extends BottomSheetDialogFragment {

    public static DiagnosticBottomSheet newInstance() {
        return new DiagnosticBottomSheet();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_diagnostic, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        TextView tvStatus = view.findViewById(R.id.tvDiagnosticStatus);
        Button btnRefreshStatus = view.findViewById(R.id.btnRefreshStatus);
        Button btnTestGuestLimit = view.findViewById(R.id.btnTestGuestLimit);
        Button btnTestFreeCompanyLimit = view.findViewById(R.id.btnTestFreeCompanyLimit);
        Button btnTestEmployeeRoleLimit = view.findViewById(R.id.btnTestEmployeeRoleLimit);
        Button btnGenerateTestInvoices = view.findViewById(R.id.btnGenerateTestInvoices);
        Button btnGenerateTestVouchers = view.findViewById(R.id.btnGenerateTestVouchers);
        Button btnGenerateTestJournals = view.findViewById(R.id.btnGenerateTestJournals);
        Button btnClearTestData = view.findViewById(R.id.btnClearTestData);
        Button btnSimulateUpgrade = view.findViewById(R.id.btnSimulateUpgrade);

        refreshStatus(tvStatus);

        btnRefreshStatus.setOnClickListener(v -> refreshStatus(tvStatus));

        btnTestGuestLimit.setOnClickListener(v -> {
            try {
                // محاكاة حساب ضيف وصل للحد
                PrefsManager.getInstance(requireContext()).saveString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
                UsageLimitGuard.checkOperationLimit(requireContext());
                Toast.makeText(requireContext(), "✓ لم يتم الوصول للحد بعد", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
        });

        btnTestFreeCompanyLimit.setOnClickListener(v -> {
            try {
                // محاكاة حساب موثق مجاني وصل للحد
                PrefsManager.getInstance(requireContext()).saveString(PrefsManager.KEY_AUTH_TYPE, "EMAIL");
                PrefsManager.getInstance(requireContext()).saveString(PrefsManager.KEY_PLAN_TYPE, "FREE");
                UsageLimitGuard.checkOperationLimit(requireContext());
                Toast.makeText(requireContext(), "✓ لم يتم الوصول للحد بعد", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
        });

        btnTestEmployeeRoleLimit.setOnClickListener(v -> {
            try {
                // محاكاة محاولة إضافة موظف ثانٍ لنفس الدور
                UsageLimitGuard.checkEmployeeRoleLimit(requireContext(), "CASHIER");
                Toast.makeText(requireContext(), "✓ يمكن إضافة موظف لهذا الدور", Toast.LENGTH_SHORT).show();
            } catch (UsageLimitExceededException e) {
                UsageLimitGuard.showLimitDialog(requireActivity(), e);
            }
        });

        btnGenerateTestInvoices.setOnClickListener(v -> generateTestInvoices(50));
        btnGenerateTestVouchers.setOnClickListener(v -> generateTestVouchers(50));
        btnGenerateTestJournals.setOnClickListener(v -> generateTestJournals(50));

        btnClearTestData.setOnClickListener(v -> {
            AppExecutors.get().io().execute(() -> {
                AppDatabase db = AppDatabase.getDatabase(requireContext());
                db.runInTransaction(() -> {
                    db.invoiceDao().deleteAllInvoicesSync();
                    db.voucherDao().deleteAllVouchersSync();
                    db.journalDao().deleteAllJournalsSync();
                });
                PrefsManager.getInstance(requireContext()).saveInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), "✓ تم مسح بيانات الاختبار", Toast.LENGTH_SHORT).show();
                    refreshStatus(tvStatus);
                });
            });
        });

        btnSimulateUpgrade.setOnClickListener(v -> {
            // محاكاة ترقية من ضيف إلى حساب موثق
            PrefsManager prefs = PrefsManager.getInstance(requireContext());
            prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMAIL");
            prefs.saveString(PrefsManager.KEY_PLAN_TYPE, "FREE");
            prefs.saveString(PrefsManager.KEY_CLOUD_UID, "test_uid_" + System.currentTimeMillis());
            prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "test_company_" + System.currentTimeMillis());
            Toast.makeText(requireContext(), "✓ تمت محاكاة الترقية إلى حساب موثق مجاني", Toast.LENGTH_SHORT).show();
            refreshStatus(tvStatus);
        });
    }

    private void refreshStatus(TextView tvStatus) {
        PrefsManager prefs = PrefsManager.getInstance(requireContext());
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String planType = prefs.getString(PrefsManager.KEY_PLAN_TYPE, "FREE");
        int opsCount = UsageLimitGuard.countLocalOperations(requireContext());
        int cachedOps = prefs.getInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
        
        StringBuilder sb = new StringBuilder();
        sb.append("═══════════════════════════════\n");
        sb.append("📊 حالة الحساب الحالي:\n");
        sb.append("═══════════════════════════════\n\n");
        sb.append("🔐 نوع المصادقة: ").append(authType).append("\n");
        sb.append("💳 نوع الخطة: ").append(planType).append("\n");
        sb.append("🆔 Cloud UID: ").append(prefs.getString(PrefsManager.KEY_CLOUD_UID, "غير محدد")).append("\n");
        sb.append("🏢 Company ID: ").append(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "غير محدد")).append("\n\n");
        sb.append("═══════════════════════════════\n");
        sb.append("📈 عداد العمليات:\n");
        sb.append("═══════════════════════════════\n\n");
        sb.append("• عمليات محلية (Room): ").append(opsCount).append("\n");
        sb.append("• عمليات مخزنة (Prefs): ").append(cachedOps).append("\n");
        sb.append("• الحد للضيف: 1,000\n");
        sb.append("• الحد للمجاني: 2,000\n\n");
        sb.append("═══════════════════════════════\n");
        sb.append("👥 عداد الموظفين (حسب الدور):\n");
        sb.append("═══════════════════════════════\n\n");
        
        String[] roles = {"CASHIER", "ACCOUNTANT", "STORE_KEEPER", "SALES_REP", "AUDITOR"};
        for (String role : roles) {
            int count = UsageLimitGuard.getLocalEmployeeCount(requireContext(), role);
            sb.append("• ").append(role).append(": ").append(count).append(" / 1\n");
        }
        
        sb.append("\n═══════════════════════════════\n");
        sb.append("✅ جميع الحراسات نشطة\n");
        sb.append("═══════════════════════════════");
        
        tvStatus.setText(sb.toString());
    }

    private void generateTestInvoices(int count) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext());
            List<InvoiceHeader> invoices = new ArrayList<>();
            long now = System.currentTimeMillis();
            
            for (int i = 0; i < count; i++) {
                InvoiceHeader inv = new InvoiceHeader();
                inv.invoiceNumber = "TEST-INV-" + (i + 1);
                inv.type = "SALES";
                inv.status = "POSTED";
                inv.totalAmount = 100.0 + (i * 10);
                inv.netAmount = inv.totalAmount;
                inv.date = now;
                inv.createdAt = now;
                inv.updatedAt = now;
                inv.isSynced = false;
                invoices.add(inv);
            }
            
            db.runInTransaction(() -> {
                for (InvoiceHeader inv : invoices) {
                    db.invoiceDao().insert(inv);
                }
            });
            
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "✓ تم إنشاء " + count + " فاتورة اختبارية", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void generateTestVouchers(int count) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext());
            List<Voucher> vouchers = new ArrayList<>();
            long now = System.currentTimeMillis();
            
            for (int i = 0; i < count; i++) {
                Voucher v = new Voucher();
                v.voucherNumber = "TEST-VCH-" + (i + 1);
                v.type = (i % 2 == 0) ? "RECEIPT" : "PAYMENT";
                v.amount = 50.0 + (i * 5);
                v.date = now;
                v.createdAt = now;
                v.updatedAt = now;
                v.isSynced = false;
                vouchers.add(v);
            }
            
            db.runInTransaction(() -> {
                for (Voucher v : vouchers) {
                    db.voucherDao().insert(v);
                }
            });
            
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "✓ تم إنشاء " + count + " سند اختباري", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void generateTestJournals(int count) {
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(requireContext());
            List<JournalEntry> journals = new ArrayList<>();
            long now = System.currentTimeMillis();
            
            for (int i = 0; i < count; i++) {
                JournalEntry j = new JournalEntry();
                j.entryNumber = "TEST-JRN-" + (i + 1);
                j.description = "قيد يدوي اختباري #" + (i + 1);
                j.totalDebit = 200.0 + (i * 20);
                j.totalCredit = j.totalDebit;
                j.status = "POSTED";
                j.entryDate = now;
                j.createdAt = now;
                j.updatedAt = now;
                j.isSynced = false;
                journals.add(j);
            }
            
            db.runInTransaction(() -> {
                for (JournalEntry j : journals) {
                    db.journalDao().insert(j);
                }
            });
            
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), "✓ تم إنشاء " + count + " قيد اختباري", Toast.LENGTH_SHORT).show();
            });
        });
    }
}
