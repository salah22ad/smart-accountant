package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.*;
import com.hpp.accountantpro.utils.BankComparison.Line;
import java.util.*;
import java.io.*;
import java.time.*;

final class BankReport {
    static void choose(OperationalDetailActivity h,android.net.Uri uri){
        if(!h.valid())return;
        if(uri==null){h.finish();return;}
        AppExecutors.get().io().execute(()->{
            try(InputStream input=h.getContentResolver().openInputStream(uri)){
                if(!"content".equals(uri.getScheme()) || input==null)throw new IOException();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];
                for(int n;(n=input.read(buffer))!=-1;){
                    if(bytes.size()+n>2097152)throw new IOException();
                    bytes.write(buffer,0,n);
                }
                var bank=BankComparison.readFile(bytes.toByteArray());
                var accounts=AppDatabase.getDatabase(h).accountDao().getAllAccountsSync();
                List<String> ids=new ArrayList<>(),labels=new ArrayList<>();
                for(var a:accounts){
                    if(a.isActive && a.isLeaf && a.code!=null && a.code.startsWith(AccountConstants.CODE_BANKS)){
                        ids.add(a.id);
                        labels.add(a.name+" · "+a.code);
                    }
                }
                h.runOnUiThread(()->{
                    if(!h.valid())return;
                    h.rows(h.getString(ids.isEmpty()?R.string.bank_none:R.string.select_account),labels,
                            i->load(h,bank,ids.get(i),labels.get(i)));
                });
            }catch(Exception failure){error(h,R.string.bank_invalid);}
        });
    }

    private static void error(OperationalDetailActivity h,int msg){
        h.runOnUiThread(()->{if(h.valid())OperationalDetailActivity.failed(h,msg);});
    }

    private static void load(OperationalDetailActivity h,List<Line> bank,String id,String name){
        if(!h.valid())return;
        h.display(new android.widget.ProgressBar(h));
        AppExecutors.get().io().execute(()->{
            try{
                ZoneId zone=ZoneId.of("Asia/Aden");
                LocalDate from=bank.get(0).date,to=bank.get(bank.size()-1).date;
                var rows=AppDatabase.getDatabase(h).reportsDao().bankLines(id,
                        from.atStartOfDay(zone).toInstant().toEpochMilli(),to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
                List<Line> ledger=new ArrayList<>();
                for(var row:rows)ledger.add(new Line(Instant.ofEpochMilli(row.day).atZone(zone).toLocalDate(),
                        Math.round(row.amount*100),row.number));
                int[] statuses={R.string.bank_match,R.string.bank_only,R.string.bank_check,R.string.bank_book,R.string.bank_review};
                int[] counts=new int[statuses.length];
                List<String> labels=new ArrayList<>();
                var matches=BankComparison.compare(bank,ledger);
                for(var result:matches){
                    counts[result.category]++;
                    var line=result.line;
                    labels.add(h.getString(statuses[result.category])+" · "+line.date+"\n"+line.reference+
                            (result.ledger==null?"":" · "+result.ledger)+"\n"+UIHelper.formatSmartAmount(line.cents/100d));
                }
                var chart=new ReportChart(R.string.bank_title,false);
                for(int i=0;i<counts.length;i++)chart.add(statuses[i],(double)counts[i]);
                h.runOnUiThread(()->{
                    if(!h.valid())return;
                    boolean exact=counts[0]==matches.size();
                    if(exact)labels.add(0,h.getString(R.string.bank146_action)+"\n"+bank.size());
                    h.render(name+"\n"+from+" — "+to+"\n"+h.getString(R.string.bank_note),labels,
                            exact?index->{if(index==0)confirm(h,id,name,matches,from,to);}:null,true,chart);
                });
            }catch(RuntimeException failure){error(h,R.string.review_error);}
        });
    }

    private static void confirm(OperationalDetailActivity h,String account,String name,
                                List<BankComparison.Result> matches,LocalDate from,LocalDate to){
        String company=NotificationHelper.company(h),uid=NotificationHelper.uid();
        if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
        var sheet=new com.hpp.accountantpro.ui.base.ActionSheet(h).title(R.string.bank146_action)
                .setMessage(name+"\n"+from+" — "+to+"\n"+h.getString(R.string.bank146_note,matches.size()))
                .setPositiveButton(R.string.bank146_action,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(button->{
            if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
            button.setEnabled(false);
            List<Map<String,Object>> lines=new ArrayList<>();
            for(var match:matches){
                Map<String,Object> line=new HashMap<>();
                line.put("number",match.ledger);
                line.put("reference",match.line.reference);
                line.put("date",match.line.date.toString());
                line.put("cents",match.line.cents);
                lines.add(line);
            }
            Map<String,Object> data=new HashMap<>();
            data.put("accountId",account);
            data.put("companyId",company);
            data.put("lines",lines);
            com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("confirmBankStatement")
                    .call(data).addOnCompleteListener(task->{
                        if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
                        int result=R.string.bank146_error;
                        if(task.isSuccessful() && task.getResult().getData() instanceof Map){
                            Object status=((Map<?,?>)task.getResult().getData()).get("status");
                            if("EXISTS".equals(status))result=R.string.bank146_repeat;
                            if("CONFIRMED".equals(status))result=R.string.bank146_done;
                        }
                        sheet.dismiss();
                        android.widget.Toast.makeText(h,result,android.widget.Toast.LENGTH_LONG).show();
                    });
        });
        sheet.show();
    }
}
