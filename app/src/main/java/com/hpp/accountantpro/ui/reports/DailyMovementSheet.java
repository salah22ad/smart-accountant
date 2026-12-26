package com.hpp.accountantpro.ui.reports;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.ReportRow;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public class DailyMovementSheet extends ExpressiveBottomSheetDialogFragment {
    private int generation;
    private LinearLayout items;
    private final Calendar day = Calendar.getInstance();
    private boolean shift;
    private String closedId, closedNumber;
    private String label;

    @Override protected int getContentLayoutRes() { return R.layout.sheet_daily_movements; }

    @Override protected void onSheetViewCreated(View view, Bundle state) {
        ((TextView)view.findViewById(R.id.tv_picker_title)).setText(R.string.staff_daily);
        items = view.findViewById(R.id.ll_picker_items);
        load();
    }

    private void load() {
        int request = ++generation;
        User u = SessionManager.getInstance(requireContext()).getCurrentUser();
        if (u == null) return;
        var db = AppDatabase.getDatabase(requireContext());
        day.set(Calendar.HOUR_OF_DAY,0);
        day.set(Calendar.MINUTE,0);
        day.set(Calendar.SECOND,0);
        day.set(Calendar.MILLISECOND,0);
        Calendar next = (Calendar)day.clone();
        next.add(Calendar.DAY_OF_MONTH,1);
        long start = day.getTimeInMillis(), end = next.getTimeInMillis();
        String selected = closedId;
        boolean byShift = shift || selected != null;
        items.removeAllViews();
        label = selected != null ? "Z · " + closedNumber : byShift ? "X · الوردية المفتوحة" : android.text.format.DateFormat.format("dd/MM/yyyy", day).toString();
        button(label, v -> new android.app.DatePickerDialog(requireContext(), (picker,y,m,d) -> {
            day.set(y,m,d); closedId=null; shift=false; load();
        },day.get(Calendar.YEAR),day.get(Calendar.MONTH),day.get(Calendar.DAY_OF_MONTH)).show());
        if (u.requireShiftOpening) button(byShift ? "العودة إلى اليوم المحدد" : "الوردية المفتوحة", v -> {
            closedId=null; shift = !byShift; load();
        });
        AppExecutors.get().io().execute(() -> {
            var open = selected == null ? db.shiftDao().getOpenShiftForUserSync(u.id) : db.shiftDao().getByIdSync(selected);
            Map<String,String> closed = new LinkedHashMap<>();
            if (!byShift && u.requireShiftOpening) {
                try (var c = db.getOpenHelper().getReadableDatabase().query(
                        "SELECT id,shift_number FROM cash_shifts WHERE user_id=? AND closed_at>=? AND closed_at<? "
                        + "AND status IN ('CLOSED','PENDING_HANDOVER') ORDER BY closed_at DESC",new Object[]{u.id,start,end})) {
                    while (c.moveToNext()) closed.put(c.getString(0),c.getString(1));
                }
            }
            var rows = new ArrayList<ReportRow>();
            if (!byShift || (open != null && u.id.equals(open.userId))) {
                if (byShift) {
                    String common = ",1,";
                    String where = " FROM cash_shifts WHERE user_id=? AND id=?";
                    Object[] key = {u.id,open.id};
                    add(db,rows,"SELECT 'عهدة الافتتاح'" + common + "opening_balance" + where,key);
                    if (selected != null) {
                        add(db,rows,"SELECT 'المتوقع'" + common + "expected_closing_balance" + where,key);
                        add(db,rows,"SELECT 'الجرد الفعلي'" + common + "actual_closing_balance" + where,key);
                        add(db,rows,"SELECT 'فرق الجرد'" + common + "variance" + where,key);
                    }
                }
                Object[] args = byShift ? new Object[]{u.id,open.id} : new Object[]{u.id,start,end};
                String filter = " WHERE user_id=? AND is_deleted=0 AND " +
                        (byShift ? "shift_id=?" : "date>=? AND date<?");
                collect(db,u,rows,filter,args);
            }
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!isAdded() || getView()==null || request!=generation) return;
                closed.forEach((id,number) -> button("Z · " + number, v -> {
                    closedId=id; closedNumber=number; shift=false; load();
                }));
                render(rows);
            });
        });
    }

    private void collect(AppDatabase db,User u,List<ReportRow> rows,String filter,Object[] args) {
        if ("PURCHASE_REP".equals(u.roleCode) && u.canAccessPurchases) {
            add(db,rows,"SELECT CASE type WHEN 'PURCHASE' THEN 'المشتريات' ELSE 'مرتجعات المشتريات' END,"
                    + "COUNT(*),SUM(net_amount) FROM invoice_headers" + filter
                    + " AND status='POSTED' AND type IN ('PURCHASE','PURCHASE_RETURN') GROUP BY type",args);
            add(db,rows,"SELECT 'المدفوعات',COUNT(*),SUM(amount) FROM vouchers v" + filter
                    + " AND type='PAYMENT' AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_id=v.id "
                    + "AND j.status='REVERSED' AND j.is_deleted=0) HAVING COUNT(*)>0",args);
        }
        if ("STORE_KEEPER".equals(u.roleCode) && u.canAccessInventory) {
            String where = filter.replace("date", "movement_date");
            if (u.defaultStoreId != null && !u.defaultStoreId.trim().isEmpty()) {
                where += " AND store_id=?";
                args = Arrays.copyOf(args,args.length+1);
                args[args.length-1] = u.defaultStoreId;
            }
            for (String column : new String[]{"quantity_in","quantity_out"}) {
                String direction = column.equals("quantity_in") ? "وارد" : "صادر";
                add(db,rows,"SELECT '" + direction + " · ' || COALESCE((SELECT name FROM products p WHERE p.id=m.product_id),product_id)"
                        + " || ' · ' || movement_type, COUNT(*), SUM(" + column + ") FROM stock_movements m"
                        + where + " AND " + column + ">0 GROUP BY product_id,movement_type ORDER BY 1",args);
            }
        }
        if (("CASHIER".equals(u.roleCode) || "SALES_REP".equals(u.roleCode)) && u.canViewMySales) {
            sales(db,rows,filter,args);
            if ("SALES_REP".equals(u.roleCode)) {
                add(db,rows,"SELECT 'صافي · ' || COALESCE((SELECT name FROM partners p WHERE p.id=h.partner_id),'عميل نقدي'),"
                        + "COUNT(*),SUM(CASE type WHEN 'SALES' THEN net_amount ELSE -net_amount END) FROM invoice_headers h"
                        + filter + " AND status='POSTED' AND type IN ('SALES','SALES_RETURN') GROUP BY partner_id",args);
                add(db,rows,"SELECT 'تحصيل مستقل · ' || COALESCE((SELECT name FROM partners p WHERE p.id=v.partner_id),'نقدي'),"
                        + "COUNT(*),SUM(amount) FROM vouchers v" + filter
                        + " AND type='RECEIPT' AND COALESCE(invoice_id,'')='' AND NOT EXISTS "
                        + "(SELECT 1 FROM journal_entries j WHERE j.reference_id=v.id AND j.status='REVERSED' AND j.is_deleted=0)"
                        + " GROUP BY partner_id",args);
            }
        }
    }

    private void sales(AppDatabase db,List<ReportRow> rows,String filter,Object[] args) {
        String invoices = " FROM invoice_headers" + filter + " AND status='POSTED'";
        add(db,rows,"SELECT CASE type WHEN 'SALES' THEN 'المبيعات' ELSE 'المرتجعات' END,COUNT(*),SUM(net_amount)"
                + invoices + " AND type IN ('SALES','SALES_RETURN') GROUP BY type",args);
        add(db,rows,"SELECT 'صافي المبيعات',COUNT(*),SUM(CASE type WHEN 'SALES' THEN net_amount ELSE -net_amount END)"
                + invoices + " AND type IN ('SALES','SALES_RETURN') HAVING COUNT(*)>0",args);
        add(db,rows,"SELECT 'الرصيد الآجل المتبقي',COUNT(*),SUM(remaining_amount)" + invoices +
                " AND type='SALES' AND remaining_amount>0 HAVING COUNT(*)>0",args);
        add(db,rows,"SELECT CASE type WHEN 'RECEIPT' THEN 'المقبوضات' ELSE 'المدفوعات' END,COUNT(*),SUM(amount) FROM vouchers"
                + filter + " AND type IN ('RECEIPT','PAYMENT') AND NOT EXISTS (SELECT 1 FROM journal_entries j "
                + "WHERE j.reference_id=vouchers.id AND j.status='REVERSED' AND j.is_deleted=0) GROUP BY type",args);
    }

    private void add(AppDatabase db,List<ReportRow> rows,String sql,Object[] args) {
        try (var c = db.getOpenHelper().getReadableDatabase().query(sql,args)) {
            while (c.moveToNext()) {
                var row = new ReportRow();
                row.name = c.getString(0);
                row.count = c.getDouble(1);
                row.total = c.getDouble(2);
                rows.add(row);
            }
        }
    }

    private void button(String title,View.OnClickListener click) {
        MaterialButton b = new MaterialButton(requireContext());
        b.setText(title);
        b.setOnClickListener(click);
        items.addView(b);
    }

    private void render(List<ReportRow> rows) {
        if (rows.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.no_activities);
            items.addView(empty);
            return;
        }
        String title = getString(R.string.staff_daily) + " " + label.replace('/','-');
        StringBuilder body = new StringBuilder();
        for (ReportRow r : rows) {
            View card = getLayoutInflater().inflate(R.layout.item_report_card,items,false);
            ((TextView)card.findViewById(R.id.tvReportTitle)).setText(r.name);
            String value = UIHelper.formatSmartAmount(r.total);
            ((TextView)card.findViewById(R.id.tvReportDescription)).setText(value);
            ((TextView)card.findViewById(R.id.tvRecordCount)).setText(UIHelper.formatSmartAmount(r.count));
            card.findViewById(R.id.tvLastUpdated).setVisibility(View.GONE);
            ((ImageView)card.findViewById(R.id.ivReportIcon)).setImageResource(R.drawable.ic_assessment);
            items.addView(card);
            body.append(r.name).append(" · ").append(r.count).append(" · ").append(value).append("\n");
        }
        button("PDF", v -> new PdfReportManager(requireContext()).createReportPdf(title,
                new String[]{"البيان","الحركات","الإجمالي"},rows));
        ThermalPrinterManager printer = new ThermalPrinterManager(requireContext());
        if (printer.isThermalConfigured()) button("طباعة", v -> printer.printPlainText(title,body.toString(),
                new ThermalPrinterManager.PrintCallback() {
                    public void onSuccess(String msg) { showResult(msg); }
                    public void onError(String msg) { showResult(msg); }
                }));
        AppFontHelper.applyFontToViewTree(requireContext(),items);
    }

    private void showResult(String msg) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            if (isAdded()) Toast.makeText(requireContext(),msg,Toast.LENGTH_SHORT).show();
        });
    }
}
