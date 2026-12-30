package com.hpp.accountantpro.ui.reports;

import android.content.DialogInterface;
import android.text.InputType;
import android.widget.*;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class AssetReport {
    private final OperationalDetailActivity host;
    private final String uid,company;
    private final List<String> cursors=new ArrayList<>();
    private boolean busy;

    AssetReport(OperationalDetailActivity host){
        this.host=host;
        uid=NotificationHelper.uid();
        company=NotificationHelper.company(host);
    }

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid)
                && CenterReport.allowed(SessionManager.getInstance(host).getCurrentUser());
    }

    private boolean writable(){
        var u=SessionManager.getInstance(host).getCurrentUser();
        return active() && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) || u.canManageJournals);
    }

    void open(){
        Map<String,Object> request=new HashMap<>();
        if(!cursors.isEmpty()) request.put("id",cursors.get(cursors.size()-1));
        call("list",request);
    }

    @SuppressWarnings("unchecked")
    private void call(String action,Map<String,Object> request){
        boolean listing=action.equals("list");
        if(busy || !active() || (!listing && !writable()))return;
        busy=true;
        host.display(new ProgressBar(host));
        request.put("action",action);
        request.put("companyId",company);
        FirebaseFunctions.getInstance().getHttpsCallable("manageAssets").call(request).addOnCompleteListener(host,t->{
            busy=false;
            if(!active())return;
            if(!t.isSuccessful()){
                String message=String.valueOf(t.getException().getMessage());
                int error=message.contains("Closed period")?R.string.fa_closed:
                        message.contains("Account")?R.string.fa_accounts:
                        message.contains("Duplicate")?R.string.fa_duplicate:
                        message.contains("Future")?R.string.fa_future:R.string.fa_failed;
                if(listing) OperationalDetailActivity.failed(host,error);
                else {Toast.makeText(host,error,Toast.LENGTH_LONG).show();open();}
            }else if(listing){
                var result=(Map<String,Object>)t.getResult().getData();
                render((List<Map<String,Object>>)result.get("rows"),Boolean.TRUE.equals(result.get("more")));
            }else{
                if(action.equals("post"))SyncManager.triggerSyncNow(host);
                Toast.makeText(host,R.string.fa_saved,Toast.LENGTH_SHORT).show();
                open();
            }
        });
    }

    private static long number(Map<String,Object> row,String key){
        return ((Number)row.get(key)).longValue();
    }

    private static String money(long n){return UIHelper.formatSmartAmount(n/100.0);}

    private void render(List<Map<String,Object>> rows,boolean more){
        List<String> labels=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        if(writable()){labels.add(host.getString(R.string.fa_add));actions.add(this::form);}
        if(!cursors.isEmpty()){
            labels.add(host.getString(R.string.fa_prev));
            actions.add(()->{cursors.remove(cursors.size()-1);open();});
        }
        for(var row:rows){
            long cost=number(row,"cost"),acc=number(row,"accumulated");
            String label=row.get("id")+" • "+row.get("name")+"\n"+
                    host.getString(R.string.fa_values,money(cost),money(acc),money(cost-acc),money(number(row,"residual")))+
                    "\n"+row.get("posted")+" / "+row.get("life")+" • "+row.get("start")+"\n"+
                    (row.get("next")==null?host.getString(R.string.fa_done):
                    host.getString(R.string.fa_next,row.get("next"),money(number(row,"amount"))));
            labels.add(label);
            actions.add(()->review(row,label));
        }
        if(more){
            labels.add(host.getString(R.string.fa_more));
            actions.add(()->{cursors.add((String)rows.get(rows.size()-1).get("id"));open();});
        }
        host.rows(host.getString(R.string.fa_desc),labels,i->{if(active())actions.get(i).run();});
    }

    private void review(Map<String,Object> row,String label){
        String accounts=host.getString(R.string.fa_entry,((Map<?,?>)row.get("debit")).get("accountCode"),
                ((Map<?,?>)row.get("credit")).get("accountCode"));
        var sheet=new ActionSheet(host).title(R.string.fa_title).setMessage(label+"\n"+accounts)
                .setNegativeButton(android.R.string.cancel,null);
        if(writable() && row.get("next")!=null){
            if(number(row,"date")>System.currentTimeMillis())sheet.setMessage(label+"\n"+accounts+"\n"+host.getString(R.string.fa_future));
            else sheet.setPositiveButton(R.string.fa_post,(d,w)->{
                Map<String,Object> data=new HashMap<>();
                data.put("id",row.get("id"));
                data.put("month",row.get("next"));
                data.put("amount",row.get("amount"));
                call("post",data);
            });
        }
        sheet.show();
    }

    private void pickMonth(EditText field){
        java.time.YearMonth start=field.length()==0 ? java.time.YearMonth.now()
                : java.time.YearMonth.parse(NumericInputHelper.toAsciiDigits(field.getText().toString()));
        LinearLayout row=new LinearLayout(host);
        NumberPicker month=new NumberPicker(host),year=new NumberPicker(host);
        month.setMinValue(1);
        month.setMaxValue(12);
        month.setDisplayedValues(java.util.Arrays.copyOf(new java.text.DateFormatSymbols(
                host.getResources().getConfiguration().getLocales().get(0)).getMonths(),12));
        month.setValue(start.getMonthValue());
        year.setMinValue(2000);
        year.setMaxValue(2099);
        year.setWrapSelectorWheel(false);
        year.setValue(start.getYear());
        for(NumberPicker picker:new NumberPicker[]{month,year}){
            picker.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            row.addView(picker,new LinearLayout.LayoutParams(0,-2,1));
        }
        new ActionSheet(host).title(R.string.first_month134).setView(row)
                .setNegativeButton(R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(dialog,which)->
                    field.setText(java.time.YearMonth.of(year.getValue(),month.getValue()).toString())).show();
    }

    private void form(){
        if(!writable())return;
        var body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        String[] hints=host.getResources().getStringArray(R.array.fa_fields);
        EditText[] inputs=new EditText[hints.length];
        for(int i=0;i<hints.length;i++){
            EditText field=inputs[i]=new EditText(host);
            TextView label=new TextView(host);
            label.setText(hints[i]);
            label.setTextSize(13);
            label.setTextColor(host.getColor(R.color.exec_rep_text_secondary));
            field.setId(android.view.View.generateViewId());
            label.setLabelFor(field.getId());
            body.addView(label);
            if(i>=3)field.setInputType(InputType.TYPE_CLASS_NUMBER | (i<=4?InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
            if(i==2){
                field.setFocusable(false);
                field.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_my_calendar,0,0,0);
                field.setOnClickListener(v->pickMonth(field));
            }
            body.addView(field);
        }
        var sheet=new ActionSheet(host).title(R.string.fa_add).setMessage(host.getString(R.string.fa_note))
                .setView(body).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.register107,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String[] s=new String[inputs.length];
            for(int i=0;i<s.length;i++)s[i]=NumericInputHelper.toAsciiDigits(inputs[i].getText().toString()).trim();
            Map<String,Object> data=new HashMap<>();
            try{
                long cost=PayrollMath.cents(s[3].replace('٫','.')),residual=PayrollMath.cents(s[4].replace('٫','.'));
                int life=Integer.parseInt(s[5]);
                if(!s[0].matches("[a-zA-Z0-9_-]{1,100}") || s[1].isEmpty() || s[1].length()>100 ||
                        !s[2].matches("20[0-9]{2}-(0[1-9]|1[012])") || life<1 || life>1200 || cost-residual<life ||
                        !s[6].matches("52[0-9]+") || !s[7].matches("12[0-9]+") || s[7].equals("1201"))
                    throw new IllegalArgumentException();
                data.put("id",s[0]);data.put("name",s[1]);data.put("start",s[2]);
                data.put("cost",cost);data.put("residual",residual);data.put("life",life);
                data.put("expense",s[6]);data.put("contra",s[7]);
            }catch(IllegalArgumentException e){
                Toast.makeText(host,R.string.fa_invalid,Toast.LENGTH_LONG).show();
                return;
            }
            sheet.dismiss();
            call("register",data);
        });
        sheet.show();
    }
}
