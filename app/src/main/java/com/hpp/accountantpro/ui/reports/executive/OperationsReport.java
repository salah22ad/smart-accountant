package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import com.hpp.accountantpro.R;
import android.content.Intent;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.ReportRow;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.sync.ShiftSync;
import com.hpp.accountantpro.ui.reports.ReportItem;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.StaffReports;
import java.util.*;
import static com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.*;
import static com.hpp.accountantpro.ui.reports.executive.ExecutiveFinancialReportActivity.*;

public final class OperationsReport {
    public static boolean managerMode(String mode) {
        return "SHIFTS".equals(mode) || "HANDOVERS".equals(mode) || "USERS".equals(mode);
    }

    static boolean allowed(String mode, User user) {
        if (!StaffReports.allowed(user)) return false;
        if (managerMode(mode)) return ShiftSync.supervisor(user);
        return StaffReports.category(user) != 0 && ("ACTIVITY".equals(mode)
                || ("Z".equals(mode) && user.requireShiftOpening)
                || ("CUSTOMER".equals(mode) && "SALES_REP".equals(user.roleCode)));
    }

    public static void open(Context ctx, ReportItem item, long from, long to) {
        ctx.startActivity(new Intent(ctx, ExecutiveFinancialReportActivity.class)
                .putExtra("operations", item.reportType).putExtra("heading", item.title)
                .putExtra(EXTRA_RESPECT_CALLER_RANGE, true)
                .putExtra(EXTRA_FROM_DATE, from).putExtra(EXTRA_TO_DATE, to));
    }

    private final FinancialReportPayload p = new FinancialReportPayload();
    private final Map<String,List<ReportLineItem>> groups = new LinkedHashMap<>();
    private final java.text.DateFormat date = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
    private final java.text.DecimalFormat num = new java.text.DecimalFormat("#,##0.####",java.text.DecimalFormatSymbols.getInstance(Locale.US));
    private final SupportSQLiteDatabase db;

    private final Context display;
    private OperationsReport(Context ctx, String title) {
        display = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(ctx);
        db = AppDatabase.getDatabase(ctx).getOpenHelper().getReadableDatabase();
        p.title = title;
        p.operational = true;
        p.currencySymbol = ExecutiveReportsLiveBinder.resolveCurrencySymbol(ctx);
        p.showAmountInWords = false;
        p.exportHeaders = new String[]{"تفاصيل الحركة","العدد","القيمة"};
    }

    static FinancialReportPayload load(Context ctx, String mode, String title, long from, long to) {
        var user = SessionManager.getInstance(ctx).getCurrentUser();
        if (!allowed(mode,user)) throw new SecurityException();
        var report = new OperationsReport(ctx,title);
        if ("USERS".equals(mode)) report.users(from,to);
        else if (managerMode(mode) || "Z".equals(mode)) report.shifts(mode,user.id,from,to);
        else if (StaffReports.category(user)==3) report.stock(user.id,user.defaultStoreId,from,to);
        else report.documents(user,from,to,"CUSTOMER".equals(mode));
        for (var group : report.groups.entrySet()) {
            double sum = 0;
            for (var line : group.getValue()) sum += line.amount;
            report.p.groups.add(new ReportGroup(group.getKey(),report.display.getString(R.string.activity_metric_5),sum,group.getValue(),true,null,null));
        }
        return report.p;
    }

    private ReportLineItem add(String group, String label, String detail, double value) {
        return add(group,label,detail,value,null,ReportLineItem.TONE_NONE);
    }

    private ReportLineItem add(String group,String label,String detail,double value,String badge,int tone) {
        var line = new ReportLineItem(label,detail,value,value<0,badge,tone);
        groups.computeIfAbsent(group,k -> new ArrayList<>()).add(line);
        var row = new ReportRow();
        row.name = group+(badge==null?"":" · "+badge)+" · "+label+" · "+detail;
        row.count = 1;
        row.total = value;
        p.exportRows.add(row);
        return line;
    }

    private KpiItem metric(String name,double value) {
        return new KpiItem(name,num.format(value),null);
    }

    private static final String SHIFTS = "SELECT s.id,s.shift_number,COALESCE(NULLIF(NULLIF(TRIM(s.user_name),''),s.user_id),NULLIF(cashier.full_name,s.user_id),''),s.status,s.opened_at,s.closed_at,s.opening_balance,s.expected_closing_balance,s.actual_closing_balance,s.variance,s.transit_amount,u.full_name,s.approved_at, (SELECT SUM(j.total_debit) FROM journal_entries j WHERE j.reference_id=s.id AND j.reference_type='SHIFT_APPROVAL' AND j.status='POSTED' AND j.is_deleted=0) ,s.notes FROM cash_shifts s LEFT JOIN users cashier ON cashier.id=s.user_id LEFT JOIN users u ON u.id=s.approved_by WHERE ";
    private static final String CLOSED = "s.status IN ('CLOSED','PENDING_HANDOVER') AND s.closed_at BETWEEN ? AND ?";
    private static final String OVERLAP = "s.opened_at<=? AND (s.status='OPEN' OR s.closed_at>=?)";

    private static final String UNLINKED = "SELECT j.reference_id,j.entry_number,j.description,j.total_debit,j.entry_date FROM journal_entries j WHERE j.is_deleted=0 AND j.status='POSTED' AND j.reference_type GLOB 'SHIFT_*' AND j.entry_date BETWEEN ? AND ? AND (?=1 OR j.reference_type IN ('SHIFT_HANDOVER','SHIFT_TRANSIT','SHIFT_APPROVAL','SHIFT_HANDOVER_SHORTAGE','SHIFT_HANDOVER_SURPLUS')) AND NOT EXISTS (SELECT 1 FROM cash_shifts s WHERE s.id=j.reference_id) ORDER BY j.entry_date DESC";

    private void shifts(String mode,String uid,long from,long to) {
        boolean all = mode.equals("SHIFTS"), own = mode.equals("Z");
        String where = all ? OVERLAP : CLOSED + (own ? " AND s.user_id=?" : "");
        Object[] args = all ? new Object[]{to,from} : own ? new Object[]{from,to,uid} : new Object[]{from,to};
        int open=0,closed=0;
        double pending=0, variance=0;
        try (var c=db.query(SHIFTS+where+" ORDER BY s.opened_at DESC",args)) {
            while (c.moveToNext()) {
                boolean active="OPEN".equals(c.getString(3));
                boolean waiting="PENDING_HANDOVER".equals(c.getString(3));
                String state=active?"مفتوحة":waiting?"بانتظار الاعتماد":c.getLong(12)>0?"معتمدة":"تسليم مباشر";
                String info=date.format(c.getLong(4))+" · عهدة "+num.format(c.getDouble(6));
                if (active) open++;
                else {
                    closed++;
                    info+="\nإغلاق "+date.format(c.getLong(5))+" · المتوقع "+num.format(c.getDouble(7))
                            +" · المعدود "+num.format(c.getDouble(8))+" · الفرق "+num.format(c.getDouble(9));
                    variance+=c.getDouble(9);
                    if (waiting) pending+=c.getDouble(10);
                    if (c.getLong(12)>0) info+="\nاعتماد "+(c.isNull(11)?"":c.getString(11))+" "+date.format(c.getLong(12));
                    if (c.getLong(12)>0 && !c.isNull(13)) {
                        info+="\nالمستلم "+num.format(c.getDouble(13))+" · فرق الاستلام "
                                +num.format(c.getDouble(13)-c.getDouble(10));
                    }
                    p.finalTotalAmount+=c.getDouble(8);
                }
                if (!c.isNull(14) && !c.getString(14).trim().isEmpty()) info+="\n"+c.getString(14);
                add(state,(clean(c.getString(2)).isEmpty()?display.getString(R.string.staff139_unknown):c.getString(2))+" · "+c.getString(1)+" ‹ القيود",info,
                        active?c.getDouble(6):c.getDouble(8)).shiftId=c.getString(0);
            }
        }
        if (!own) {
            try (var c=db.query(UNLINKED,new Object[]{from,to,all?1:0})) {
                while(c.moveToNext()) {
                    add("قيود بلا سجل وردية متزامن · خارج إجمالي الإغلاق",c.getString(1),
                        date.format(c.getLong(4))+" · "+clean(c.getString(2)),c.getDouble(3)).shiftId=c.getString(0);
                }
            }
        }
        p.kpi1=metric("عدد الورديات",open+closed);
        p.kpi2=metric("المغلقة",closed);
        p.kpi3=metric("رصيد معلق",pending);
        p.kpi4=metric("صافي الفروق",variance);
        p.finalTotalLabel="المعدود عند الإغلاق";
    }

    private static final String INVOICES = "SELECT h.type,h.invoice_number,h.date,COALESCE(p.name,'نقدي'),h.net_amount,h.paid_amount,h.remaining_amount FROM invoice_headers h LEFT JOIN partners p ON p.id=h.partner_id WHERE h.status='POSTED' AND h.is_deleted=0 AND h.user_id=? AND h.date BETWEEN ? AND ? AND h.type IN (?,?) ORDER BY h.date DESC";
    private static final String CASH = "SELECT v.type,v.voucher_number,v.date,COALESCE(p.name,v.description,''),v.amount FROM vouchers v LEFT JOIN partners p ON p.id=v.partner_id WHERE v.user_id=? AND (?=0 OR COALESCE(v.invoice_id,'')='') AND v.date BETWEEN ? AND ? AND v.is_deleted=0 AND v.type IN ('RECEIPT','PAYMENT') AND NOT EXISTS (SELECT 1 FROM journal_entries j WHERE j.reference_id=v.id AND j.status='REVERSED' AND j.is_deleted=0 AND j.reference_type IN ('RECEIPT','PAYMENT')) ORDER BY v.date DESC";

    private void documents(User user,long from,long to,boolean customer) {
        String type=StaffReports.category(user)==2?"PURCHASE":"SALES";
        String name=type.equals("SALES")?"المبيعات":"المشتريات";
        double gross=0,refund=0,in=0,out=0;
        try (var c=db.query(INVOICES,new Object[]{user.id,from,to,type,type+"_RETURN"})) {
            while(c.moveToNext()) {
                boolean back=!type.equals(c.getString(0));
                double value=Math.abs(c.getDouble(4));
                if(back) refund+=value; else gross+=value;
                add(customer?c.getString(3)+" · الفواتير":name+" والمرتجعات",
                        (back?"مرتجع ":"فاتورة ")+c.getString(1)+" · "+c.getString(3),
                        date.format(c.getLong(2))+" · المدفوع "+num.format(c.getDouble(5))
                        +" · المتبقي "+num.format(c.getDouble(6)),back?-value:value);
            }
        }
        try (var c=db.query(CASH,new Object[]{user.id,customer?1:0,from,to})) {
            while(c.moveToNext()) {
                boolean receipt="RECEIPT".equals(c.getString(0));
                double value=c.getDouble(4);
                if(receipt) in+=value; else out+=value;
                add(customer?c.getString(3)+" · السندات":"حركة السندات",
                        (receipt?"قبض ":"صرف ")+c.getString(1)+" · "+c.getString(3),date.format(c.getLong(2)),receipt?value:-value);
            }
        }
        p.kpi1=metric(name,gross);
        p.kpi2=metric("المرتجعات",refund);
        p.kpi3=metric("المقبوضات",in);
        p.kpi4=metric("المدفوعات",out);
        p.finalTotalLabel="صافي "+name;
        p.finalTotalAmount=gross-refund;
    }

    private static final String STOCK = "SELECT m.movement_date,COALESCE(p.name,m.product_id),m.movement_type,m.quantity_in,m.quantity_out,m.store_id FROM stock_movements m LEFT JOIN products p ON p.id=m.product_id WHERE m.is_deleted=0 AND m.user_id=? AND (? IS NULL OR m.store_id=?) AND m.movement_date BETWEEN ? AND ? ORDER BY m.movement_date DESC";
    private void stock(String uid,String store,long from,long to) {
        int in=0,out=0;
        Set<String> stores=new HashSet<>();
        if (store!=null && store.trim().isEmpty()) store=null;
        try(var c=db.query(STOCK,new Object[]{uid,store,store,from,to})) {
            while(c.moveToNext()) {
                stores.add(c.getString(5));
                if(c.getDouble(3)>0) in++;
                if(c.getDouble(4)>0) out++;
                add(c.getString(1),kind("STOCK_"+c.getString(2))+" · "+date.format(c.getLong(0)),
                        "وارد "+num.format(c.getDouble(3))+" · صادر "+num.format(c.getDouble(4)),1);
            }
        }
        p.kpi1=metric("الأصناف",groups.size());
        p.kpi2=metric("حركات واردة",in);
        p.kpi3=metric("حركات صادرة",out);
        p.kpi4=metric("المخازن",stores.size());
        counts();
    }

    private void counts() {
        p.countsOnly=true;
        p.currencySymbol="";
        p.finalTotalLabel=display.getString(R.string.activity_metric_4);
        p.finalTotalAmount=p.exportRows.size();
    }

    private static final String USERS = "SELECT COALESCE(NULLIF(NULLIF(u.full_name,''),a.uid),NULLIF(a.actor,a.uid),''),a.at_ms,a.kind,a.detail,a.uid FROM (SELECT user_id uid,NULL actor,date at_ms,type kind,invoice_number detail FROM invoice_headers WHERE is_deleted=0 AND status='POSTED' UNION ALL SELECT user_id,NULL,date,type,voucher_number FROM vouchers WHERE is_deleted=0 UNION ALL SELECT m.user_id,NULL,m.movement_date,'STOCK_'||m.movement_type,COALESCE(h.invoice_number||' · ','')||COALESCE(p.name,'') FROM stock_movements m LEFT JOIN products p ON p.id=m.product_id LEFT JOIN invoice_headers h ON h.id=m.reference_id WHERE m.is_deleted=0 UNION ALL SELECT user_id,user_name,timestamp,action_type,details FROM audit_logs WHERE is_deleted=0) a LEFT JOIN users u ON u.id=a.uid WHERE a.at_ms BETWEEN ? AND ? ORDER BY a.at_ms DESC";
    private String kind(String raw) {
        String code=raw==null?"":raw.toUpperCase(Locale.ROOT).replaceFirst("^POST_","");
        int key;
        switch(code) {
            case "SALES": case "SALE": key=R.string.ops_sales; break;
            case "PURCHASE": key=R.string.ops_purchase; break;
            case "SALES_RETURN": case "SALE_RETURN": key=R.string.ops_sr; break;
            case "PURCHASE_RETURN": key=R.string.ops_pr; break;
            case "RECEIPT": key=R.string.ops_receipt; break;
            case "PAYMENT": key=R.string.ops_payment; break;
            case "OPENING": case "STOCK_OPENING": key=R.string.ops_opening; break;
            case "STOCK_PURCHASE": case "STOCK_SALES_RETURN": case "STOCK_IN": key=R.string.ops_in; break;
            case "STOCK_SALE": case "STOCK_PURCHASE_RETURN": case "STOCK_OUT": key=R.string.ops_out; break;
            case "BOX_TRANSFER": case "TRANSFER": case "STOCK_TRANSFER": key=R.string.ops_transfer; break;
            case "STOCK_AUDIT": case "STOCK_ADJUSTMENT": key=R.string.ops_audit; break;
            case "REVERSAL": key=R.string.ops_reversal; break;
            case "MANUAL": case "JOURNAL": key=R.string.ops_entry; break;
            default: key=code.startsWith("SHIFT")?R.string.ops_shift:code.startsWith("STOCK_")?R.string.ops_stock:R.string.ops_other;
        }
        return display.getString(key);
    }

    private String clean(String text) {
        return text==null?"":text.replaceAll("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}","").trim();
    }

    private void users(long from,long to) {
        Set<String> ids=new HashSet<>();
        Set<String> kinds=new HashSet<>();
        Set<String> days=new HashSet<>();
        try(var c=db.query(USERS,new Object[]{from,to})) {
            while(c.moveToNext()) {
                ids.add(c.getString(4));
                kinds.add(c.getString(2));
                String time=date.format(c.getLong(1));
                days.add(time.substring(0,10));
                String actor=clean(c.getString(0)), code=c.getString(2);
                int tone=Arrays.asList("SALES","RECEIPT","PURCHASE_RETURN","STOCK_PURCHASE").contains(code)
                    ?ReportLineItem.TONE_DEBIT:Arrays.asList("PURCHASE","PAYMENT","SALES_RETURN","STOCK_SALE").contains(code)
                    ?ReportLineItem.TONE_CREDIT:ReportLineItem.TONE_BALANCED;
                add(actor.isEmpty()?display.getString(R.string.ops_user):actor,time,clean(c.getString(3)),1,kind(code),tone);
            }
        }
        p.kpi1=metric(display.getString(R.string.activity_metric_0),ids.size());
        p.kpi2=metric(display.getString(R.string.activity_metric_1),days.size());
        p.kpi3=metric(display.getString(R.string.activity_metric_2),kinds.size());
        p.kpi4=metric(display.getString(R.string.activity_metric_3),p.exportRows.size());
        counts();
    }
}
