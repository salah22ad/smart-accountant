package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.QuerySnapshot;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.dao.JournalDao.PayrollSource;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.PayrollMath;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

final class PayrollSelection {
    private final Activity host;
    private final Map<String,PayrollSource> eligible=new LinkedHashMap<>();
    private final Map<String,Long> selected=new LinkedHashMap<>();

    PayrollSelection(Activity host,List<PayrollSource> rows,QuerySnapshot history){
        this.host=host;
        Map<String,Long> used=new HashMap<>(), legacy=new HashMap<>();
        for(var doc:history){
            Object allocations=doc.get("allocations");
            if(allocations instanceof List<?>){
                for(Object item:(List<?>)allocations){
                    Map<?,?> entry=(Map<?,?>)item;
                    used.merge((String)entry.get("id"),((Number)entry.get("amount")).longValue(),Math::addExact);
                }
            }else{
                for(String kind:new String[]{"advance","shortage"}){
                    Long amount=doc.getLong(kind), time=doc.getLong("accruedAt");
                    if(amount!=null && amount>0) legacy.merge(kind,time==null?Long.MAX_VALUE:time,Math::max);
                }
            }
        }
        for(var row:rows){
            row.cents-=used.getOrDefault(row.id,0L);
            if(row.cents>0 && row.posted>legacy.getOrDefault(row.kind,0L)) eligible.put(row.id,row);
        }
    }

    long total(String kind){
        long sum=0;
        for(var item:selected.entrySet()) if(eligible.get(item.getKey()).kind.equals(kind))
            sum=Math.addExact(sum,item.getValue());
        return sum;
    }

    List<Map<String,Object>> allocations(){
        List<Map<String,Object>> result=new ArrayList<>();
        for(var item:selected.entrySet()){
            var row=eligible.get(item.getKey());
            Map<String,Object> data=new HashMap<>();
            data.put("id",row.id);
            data.put("number",row.number);
            data.put("kind",row.kind);
            data.put("amount",item.getValue());
            result.add(data);
        }
        return result;
    }

    private static String money(long value){return BigDecimal.valueOf(value,2).toPlainString();}

    void add(LinearLayout form,String kind,int label){
        List<PayrollSource> list=new ArrayList<>();
        for(var row:eligible.values()) if(kind.equals(row.kind)) list.add(row);
        Button button=new Button(host);
        form.addView(button);
        Runnable refresh=()->{
            button.setText(host.getString(label)+"  •  "+money(total(kind)));
            OperationalDetailActivity.style(button);
        };
        refresh.run();
        button.setOnClickListener(v->{
            ActionSheet sheet=new ActionSheet(host).title(label).setNegativeButton(android.R.string.ok,null);
            if(list.isEmpty()) sheet.setMessage(host.getString(R.string.pay91_empty));
            else{
                RecyclerView recycler=new RecyclerView(host);
                recycler.setLayoutManager(new LinearLayoutManager(host));
                recycler.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>(){
                    public int getItemCount(){return list.size();}
                    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
                        TextView text=new TextView(host);
                        int pad=(int)(16*host.getResources().getDisplayMetrics().density);
                        text.setPadding(pad,pad,pad,pad);
                        text.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
                        text.setFocusable(true);
                        return new RecyclerView.ViewHolder(text){};
                    }
                    public void onBindViewHolder(RecyclerView.ViewHolder holder,int index){
                        PayrollSource row=list.get(index);
                        TextView text=(TextView)holder.itemView;
                        String date=Instant.ofEpochMilli(row.posted).atZone(ZoneId.of("Asia/Aden")).toLocalDate().toString();
                        text.setText(row.number+"  •  "+date+"\n"+(row.description==null?"":row.description+"\n")
                                +host.getString(R.string.pay91_available)+"  "+money(row.cents)
                                +(selected.containsKey(row.id)?"   ✓ "+money(selected.get(row.id)):""));
                        OperationalDetailActivity.style(text);
                        text.setOnClickListener(v2->amount(row,()->{refresh.run();notifyItemChanged(index);}));
                    }
                });
                sheet.setView(recycler);
            }
            sheet.show();
        });
    }

    private void amount(PayrollSource row,Runnable refresh){
        EditText input=new EditText(host);
        input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(money(selected.getOrDefault(row.id,row.cents)));
        input.setSelectAllOnFocus(true);
        ActionSheet sheet=new ActionSheet(host).title(row.number)
                .setMessage(host.getString(R.string.pay91_available)+"  "+money(row.cents))
                .setView(input).setPositiveButton(R.string.pay91_apply,null)
                .setNegativeButton(android.R.string.cancel,null);
        if(selected.containsKey(row.id)) sheet.setNeutralButton(R.string.pay91_remove,(d,w)->{
            selected.remove(row.id);
            refresh.run();
        });
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(selected.size()>=100 && !selected.containsKey(row.id)){
                input.setError(host.getString(R.string.pay91_limit));
                return;
            }
            try{
                long value=PayrollMath.cents(input.getText().toString());
                if(value<=0 || value>row.cents) throw new IllegalArgumentException();
                selected.put(row.id,value);
            }catch(IllegalArgumentException e){
                input.setError(host.getString(R.string.pay91_invalid));
                return;
            }
            refresh.run();
            sheet.dismiss();
        });
        sheet.show();
    }
}
