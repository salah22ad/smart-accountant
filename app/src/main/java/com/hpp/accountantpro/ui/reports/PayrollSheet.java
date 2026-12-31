package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

final class PayrollSheet {
    private static final ZoneId ZONE=ZoneId.of("Asia/Aden");
    private static final String[] KEYS={"salary","allowance","bonus","commission","deduction","advance","shortage","expense","net"};
    private static final int[] LABELS={R.string.pay85_salary,R.string.pay85_allowance,R.string.pay85_bonus,
            R.string.pay85_commission,R.string.pay85_deduction,R.string.pay85_advance,R.string.pay85_shortage,
            R.string.pay85_expense,R.string.pay85_net};
    private final Activity host;
    private final String company,uid;
    private final YearMonth month;

    static boolean allowed(User u){
        return u!=null && (u.isSuperAdmin || "ADMIN".equals(u.roleCode));
    }
    private PayrollSheet(Activity host,YearMonth month){
        this.host=host;
        this.month=month;
        company=NotificationHelper.company(host);
        uid=NotificationHelper.uid();
    }
    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid)
                && allowed(SessionManager.getInstance(host).getCurrentUser());
    }
    static void open(Activity host){
        YearMonth current=YearMonth.now(ZONE);
        String[] months=new String[12];
        for(int i=0;i<months.length;i++) months[i]=current.minusMonths(i).toString();
        var picker=new ActionSheet(host).title(R.string.pay85_title).setMessage(host.getString(R.string.pay85_sync))
                .setItems(months,(d,i)->new PayrollSheet(host,current.minusMonths(i)).load());
        picker.setOnCancelListener(d->host.finish());
        picker.show();
    }

    private String money(long cents){return BigDecimal.valueOf(cents,2).toPlainString();}
    private void message(int id){ if(active()) Toast.makeText(host,id,Toast.LENGTH_LONG).show(); }
    private void load(){
        if(!active()) return;
        var root=FirebaseFirestore.getInstance().collection("companies").document(company);
        var staff=root.collection("employees").get(Source.SERVER);
        var payroll=root.collection("payroll").whereEqualTo("month",month.toString()).get(Source.SERVER);
        Tasks.whenAll(staff,payroll).addOnCompleteListener(host,t->{
            if(!active()) return;
            if(!t.isSuccessful()){OperationalDetailActivity.failed(host,R.string.pay85_error);return;}
            Map<String,DocumentSnapshot> records=new HashMap<>();
            for(var r:payroll.getResult()) records.put(r.getString("employeeId"),r);
            List<String> labels=new ArrayList<>();
            List<Runnable> actions=new ArrayList<>();
            long outstanding=0,paid=0,commissions=0;
            for(var r:records.values()){
                boolean due="ACCRUED".equals(r.getString("state"));
                long net=r.getLong("net");
                if(due) outstanding+=net;
                else if("PAID".equals(r.getString("state"))) paid+=net;
                Long commission=r.getLong("commission");
                if(commission!=null)commissions+=commission;
                String name=r.getString("name");
                int status=due?R.string.pay85_accrued:"PAID".equals(r.getString("state"))?R.string.pay85_paid:R.string.pay85_settled;
                labels.add(name+" • "+host.getString(status)+"  "+money(net));
                actions.add(()->review(name,r.getData(),true,due));
            }
            long end=month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
            for(var e:staff.getResult()){
                if(records.containsKey(e.getId()) || !Boolean.TRUE.equals(e.getBoolean("isActive"))
                        || Boolean.TRUE.equals(e.getBoolean("isDeleted")) || (e.getLong("hireDate")!=null && e.getLong("hireDate")>=end)) continue;
                String name=e.getString("fullName");
                Double base=e.getDouble("baseSalary");
                long salary=base==null?0:Math.round(base*100);
                labels.add(name+" • "+host.getString(R.string.pay85_pending)+"  "+money(salary));
                actions.add(()->prepare(name,e.getId(),salary,e.getString("accountId")));
            }
            String summary=labels.isEmpty()?host.getString(R.string.pay85_empty):
                    host.getString(R.string.pay85_outstanding)+"  "+money(outstanding);
            ReportChart chart=records.isEmpty()?null:new ReportChart(R.string.pc_payroll,false)
                    .add(R.string.pay85_outstanding,outstanding/100d)
                    .add(R.string.pay85_paid,paid/100d)
                    .add(R.string.pay85_commission,commissions/100d);
            ((OperationalDetailActivity)host).render(month+" • "+summary,labels,
                    i->{if(active()) actions.get(i).run();},false,chart);
        });
    }

    private void prepare(String name,String id,long salary,String account){
        var history=FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("payroll").whereEqualTo("employeeId",id);
        var rule=CommissionPlan.ref(company,id).get(Source.SERVER);
        var previous=history.get(Source.SERVER);
        Tasks.whenAllComplete(rule,previous).addOnCompleteListener(host,t->{
            if(!active()) return;
            if(!previous.isSuccessful()){message(R.string.pay85_error);return;}
            AppExecutors.get().io().execute(()->{
                try{
                    long until=Math.min(System.currentTimeMillis(),month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli()-1);
                    var rows=AppDatabase.getDatabase(host.getApplicationContext()).journalDao().payrollSources(account,until);
                    var picker=new PayrollSelection(host,rows,previous.getResult());
                    var proposal=rule.isSuccessful()?CommissionPlan.propose(host,month,id,rule.getResult()):CommissionPlan.unavailable(host);
                    host.runOnUiThread(()->{if(active()) edit(name,id,salary,picker,proposal);});
                }catch(RuntimeException e){host.runOnUiThread(()->message(R.string.pay85_error));}
            });
        });
    }

    private void edit(String name,String id,long salary,PayrollSelection picker,CommissionPlan.Proposal proposal){
        LinearLayout form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText[] inputs=new EditText[7];
        for(int i=1;i<5;i++){
            TextView label=new TextView(host);
            label.setText(LABELS[i]);
            form.addView(label);
            inputs[i]=new EditText(host);
            inputs[i].setHint("0.00");
            inputs[i].setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            form.addView(inputs[i]);
            if(i==3 && proposal!=null){
                TextView note=new TextView(host);
                note.setText(proposal.description);
                form.addView(note);
                if(proposal.amount!=null)inputs[i].setText(proposal.amount);
            }
        }
        picker.add(form,"advance",LABELS[5]);
        picker.add(form,"shortage",LABELS[6]);
        var sheet=new ActionSheet(host).title(name+" • "+month)
                .setMessage(host.getString(LABELS[0])+"  "+money(salary)+"\n"+host.getString(R.string.pay85_note))
                .setView(form).setPositiveButton(R.string.pay85_review,null).setNegativeButton(android.R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active()) return;
            long[] n=new long[7];
            n[0]=salary;
            try {
                for(int i=1;i<5;i++) n[i]=PayrollMath.cents(inputs[i].getText().toString());
                n[5]=picker.total("advance");
                n[6]=picker.total("shortage");
                long[] sums=PayrollMath.totals(salary,n[1],n[2],n[3],n[4],n[5],n[6]);
                Map<String,Object> data=new HashMap<>();
                data.put("allocations",picker.allocations());
                data.put("employeeId",id);
                for(int i=0;i<n.length;i++) data.put(KEYS[i],n[i]);
                data.put("expense",sums[0]);
                data.put("net",sums[1]);
                review(name,data,false,false);
            }catch(IllegalArgumentException e){message(R.string.pay85_invalid);}
        });
        editor=sheet;
        sheet.show();
    }

    private ActionSheet editor;
    private boolean sending;
    private ActionSheet review(String name,Map<String,Object> data,boolean posted,boolean due){
        StringBuilder body=new StringBuilder();
        for(int i=0;i<KEYS.length;i++) body.append(host.getString(LABELS[i])).append("  ")
                .append(money(((Number)data.get(KEYS[i])).longValue())).append("\n");
        Object selected=data.get("allocations");
        if(selected instanceof List<?>) for(Object item:(List<?>)selected){
            if(!(item instanceof Map)) continue;
            Map<?,?> line=(Map<?,?>)item;
            body.append(line.get("number")).append("  •  ").append(money(((Number)line.get("amount")).longValue())).append("\n");
        }
        var sheet=new ActionSheet(host).title(name+" • "+month).setMessage(body.append(host.getString(R.string.pay85_note)))
                .setNegativeButton(R.string.close,null);
        if(!posted) sheet.setPositiveButton(R.string.pay85_accrue,(d,w)->send(data,null));
        if(due) sheet.setPositiveButton(R.string.pay85_pay,(d,w)->boxes(name,data));
        sheet.show();
        return sheet;
    }

    private void boxes(String name,Map<String,Object> data){
        if(!active()) return;
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var base=db.currencyDao().getBaseCurrencySync();
                var boxes=db.boxDao().getAllActiveBoxesSync();
                boxes.removeIf(b->base==null || !Objects.equals(b.currencyId,base.id));
                List<String> labels=new ArrayList<>();
                for(var b:boxes) labels.add(b.name+" • "+UIHelper.formatSmartAmount(b.balance));
                host.runOnUiThread(()->{
                    if(!active()) return;
                    if(boxes.isEmpty()){message(R.string.pay85_nobox);return;}
                    new ActionSheet(host).title(R.string.pay85_pay).setMessage(host.getString(R.string.pay85_check))
                            .setItems(labels.toArray(new String[0]),(d,i)->{
                                if(!active()) return;
                                var box=boxes.get(i);
                                new ActionSheet(host).title(name+" • "+month)
                                        .setMessage(box.name+"\n"+host.getString(R.string.pay85_net)+"  "+money((Long)data.get("net")))
                                        .setPositiveButton(R.string.pay85_pay,(dialog,w)->send(data,box.id))
                                        .setNegativeButton(android.R.string.cancel,null).show();
                            }).show();
                });
            }catch(RuntimeException e){host.runOnUiThread(()->message(R.string.pay85_error));}
        });
    }

    private void send(Map<String,Object> data,String box){
        if(!active() || sending) return;
        sending=true;
        if(editor!=null) editor.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
        Map<String,Object> payload=new HashMap<>();
        payload.put("companyId",company);
        payload.put("month",month.toString());
        payload.put("employeeId",data.get("employeeId"));
        payload.put("net",data.get("net"));
        payload.put("action",box==null?"accrue":"pay");
        if(box!=null) payload.put("boxId",box);
        else {
            payload.put("allocations",data.get("allocations"));
            for(int i=0;i<7;i++) payload.put(KEYS[i],data.get(KEYS[i]));
        }
        FirebaseFunctions.getInstance().getHttpsCallable("postPayroll").call(payload).addOnCompleteListener(t->{
            sending=false;
            if(!active()) return;
            if(editor!=null) editor.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
            if(t.isSuccessful()){
                if(editor!=null) editor.dismiss();
                message(R.string.pay85_success);
                SyncManager.triggerSyncNow(host);
                load();
            }else{
                Exception e=t.getException();
                if(e instanceof FirebaseFunctionsException && ((FirebaseFunctionsException)e).getCode()==FirebaseFunctionsException.Code.ALREADY_EXISTS){
                    if(editor!=null) editor.dismiss();
                    message(R.string.pay85_refresh);
                    load();
                }else if(e!=null && "PAYROLL_SOURCE".equals(e.getMessage())){
                    message(R.string.pay91_refresh);
                    if(editor!=null) editor.dismiss();
                    load();
                }else message(R.string.pay85_error);
            }
        });
    }
}
