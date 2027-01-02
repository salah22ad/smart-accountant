package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.text.InputType;
import android.widget.*;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.math.BigDecimal;
import java.util.*;

final class AnnualSettlement {
    private final Activity host;
    private final String company;
    private final int year;
    private final List<EditText[]> partners=new ArrayList<>();
    private EditText reserve,pay;
    private LinearLayout form;

    AnnualSettlement(Activity host,String company,int year){
        this.host=host;
        this.company=company;
        this.year=year;
    }
    private ActionSheet sheet(){
        return new ActionSheet(host).title(host.getString(R.string.settle204)+" · "+year);
    }
    void start(){
        var data=new HashMap<String,Object>();
        data.put("reserve",0);
        data.put("pay",0);
        data.put("partners",Collections.emptyList());
        request(data,false,true);
    }
    private EditText field(int hint,boolean number){
        var e=new EditText(host);
        e.setHint(hint);
        if(number)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setSingleLine();
        return e;
    }
    private void addPartner(){
        var row=new LinearLayout(host);
        var fields=new EditText[]{field(R.string.partner204,false),field(R.string.weight204,true)};
        partners.add(fields);
        row.addView(fields[0],new LinearLayout.LayoutParams(0,-2,2));
        row.addView(fields[1],new LinearLayout.LayoutParams(0,-2,1));
        var remove=new Button(host);
        remove.setText("−");
        remove.setContentDescription(host.getString(R.string.remove204));
        remove.setOnClickListener(v->{partners.remove(fields);form.removeView(row);});
        row.addView(remove);
        ActionSheet.styleFields(row);
        form.addView(row);
    }
    private int percent(EditText e){
        String value=e.getText().toString().trim().replace('٫','.').replace(',','.');
        int n=value.isEmpty()?0:new BigDecimal(value).movePointRight(2).intValueExact();
        if(n<0||n>10000)throw new IllegalArgumentException();
        return n;
    }
    private void edit(String summary){
        if(form==null){
            form=new LinearLayout(host);
            form.setOrientation(LinearLayout.VERTICAL);
            form.addView(reserve=field(R.string.reserve204,true));
            form.addView(pay=field(R.string.pay204,true));
            var add=new Button(host);
            add.setText(R.string.add204);
            add.setOnClickListener(v->addPartner());
            form.addView(add);
        }
        if(form.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)form.getParent()).removeView(form);
        var dialog=sheet().setMessage(summary+"\n"+host.getString(R.string.instructions204)).setView(form)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.preview204,null);
        dialog.show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            var data=new HashMap<String,Object>();
            try{
                int r=percent(reserve),d=percent(pay),total=0;
                var list=new ArrayList<Map<String,Object>>();
                for(var pair:partners){
                    var row=new HashMap<String,Object>();
                    int weight=percent(pair[1]);
                    String name=pair[0].getText().toString().trim();
                    if(name.isEmpty()||weight==0)throw new IllegalArgumentException();
                    total+=weight;
                    row.put("name",name);
                    row.put("weight",weight);
                    list.add(row);
                }
                if(r+d>10000||total!=(d==0?0:10000))throw new IllegalArgumentException();
                data.put("reserve",r);
                data.put("pay",d);
                data.put("partners",list);
            }catch(IllegalArgumentException|ArithmeticException ex){
                Toast.makeText(host,R.string.invalid204,Toast.LENGTH_LONG).show();
                return;
            }
            dialog.dismiss();
            request(data,false,false);
        });
    }
    private String amount(Map<?,?> map,String key){
        return "\u2066"+String.format(Locale.US,"%,.2f",BigDecimal.valueOf(((Number)map.get(key)).longValue(),2))+"\u2069";
    }
    private void request(Map<String,Object> data,boolean post,boolean first){
        data.put("companyId",company);
        data.put("year",year);
        data.put("action",post?"post":"preview");
        var wait=sheet().setMessage(host.getString(R.string.period_sending138)).setView(new ProgressBar(host));
        wait.setCancelable(false);
        wait.show();
        FirebaseFunctions.getInstance().getHttpsCallable("settleFiscalYear").call(data).addOnCompleteListener(task->{
            wait.dismiss();
            if(host.isFinishing()||host.isDestroyed()||!company.equals(NotificationHelper.company(host)))return;
            if(!task.isSuccessful()){
                String reason=task.getException().getMessage();
                int msg="freeze".equals(reason)?R.string.freeze204:"lock".equals(reason)?R.string.lock204:
                        "shares".equals(reason)?R.string.invalid204:"accounts".equals(reason)?R.string.accounts204:R.string.retry204;
                var error=sheet().setMessage(host.getString(msg)).setNegativeButton(android.R.string.ok,null);
                if(!post&&!first)error.setPositiveButton(R.string.edit204,(d,w)->edit(""));
                error.show();
                return;
            }
            Map<?,?> m=(Map<?,?>)task.getResult().getData();
            boolean posted=Boolean.TRUE.equals(m.get("posted"));
            String base=host.getString(R.string.result204,amount(m,"profit"),amount(m,"cumulative"),amount(m,"available"));
            if(!posted&&first&&((Number)m.get("available")).longValue()>0){edit(base);return;}
            StringBuilder detail=new StringBuilder(base).append(host.getString(R.string.summary204,
                amount(m,"saved"),amount(m,"due"),amount(m,"remaining")));
            for(Object obj:(List<?>)m.get("rows")){
                Map<?,?> row=(Map<?,?>)obj;
                detail.append("\n").append(row.get("code")).append(" · ").append(row.get("name"))
                    .append(" · ").append(amount(row,"weight")).append("%  ←  ").append(amount(row,"amount"));
            }
            if(posted){
                SyncManager.triggerSyncNow(host);
                for(String key:new String[]{"closingEntryId","allocationId"})
                    if(m.get(key)!=null)detail.append("\n").append(m.get(key));
                sheet().setMessage(host.getString(R.string.done204)+"\n"+detail).setNegativeButton(android.R.string.ok,null).show();
            }else{
                data.put("token",m.get("token"));
                var confirm=sheet().setMessage(detail+"\n\n"+host.getString(R.string.final204))
                    .setPositiveButton(R.string.post204,(d,w)->request(data,true,false));
                if(first)confirm.setNegativeButton(R.string.cancel,null);
                else confirm.setNegativeButton(R.string.edit204,(d,w)->edit(base));
                confirm.show();
            }
        });
    }
}
