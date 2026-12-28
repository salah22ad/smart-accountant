package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.text.*;
import android.widget.*;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.hpp.accountantpro.utils.SessionManager;
import java.text.DateFormat;
import java.util.*;

final class StaffHistory {
    private static final int PAGE=40;
    private final Activity host;
    private final String company,uid;
    private final BottomSheetDialog sheet;
    private final EditText search;
    private final Spinner operation;
    private final Button more;
    private final TextView status;
    private final ArrayAdapter<String> adapter;
    private final List<DocumentSnapshot> events=new ArrayList<>(), visible=new ArrayList<>();
    private final List<String> codes=Arrays.asList("","LOGIN","REPLACE","CREATE","UPDATE");
    private final String[] labels;
    private DocumentSnapshot last;

    static boolean allowed(User u) {
        return u!=null && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) || u.canManageUsers);
    }

    static void open(Activity host) {
        StaffHistory history=new StaffHistory(host);
        if(history.active()) {
            history.sheet.show();
            history.load();
        }
    }

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid)
                && allowed(SessionManager.getInstance(host).getCurrentUser());
    }

    private StaffHistory(Activity host){
        this.host=host;
        company=NotificationHelper.company(host);
        uid=NotificationHelper.uid();
        sheet=new BottomSheetDialog(host);
        LinearLayout content=new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*host.getResources().getDisplayMetrics().density);
        content.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(host);
        title.setText(R.string.staff81_title);
        title.setTextSize(20);
        content.addView(title);
        search=new EditText(host);
        search.setHint(R.string.staff81_search);
        search.setSingleLine();
        content.addView(search);
        operation=new Spinner(host);
        labels=new String[]{host.getString(R.string.staff81_all),host.getString(R.string.staff81_login),
                host.getString(R.string.staff81_replace),host.getString(R.string.staff81_create),host.getString(R.string.staff81_update)};
        operation.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,labels));
        content.addView(operation);
        status=new TextView(host);
        content.addView(status);
        ListView list=new ListView(host);
        adapter=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,new ArrayList<>());
        list.setAdapter(adapter);
        content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        more=new Button(host);
        more.setOnClickListener(v->load());
        content.addView(more);
        list.setOnItemClickListener((parent,v,index,id)->{
            if(active()) details(visible.get(index));
        });
        operation.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,android.view.View v,int i,long id){ filter(); }
            public void onNothingSelected(AdapterView<?> a){}
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int n,int m){}
            public void onTextChanged(CharSequence s,int i,int n,int m){}
            public void afterTextChanged(Editable e){ filter(); }
        });
        sheet.setContentView(content);
        content.getLayoutParams().height=(int)(host.getResources().getDisplayMetrics().heightPixels*.78);
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
    }

    private void load(){
        if(!active()) { sheet.dismiss(); return; }
        more.setEnabled(false);
        more.setText("…");
        Query q=FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("staff_history").orderBy("createdAt",Query.Direction.DESCENDING).limit(PAGE);
        if(last!=null) q=q.startAfter(last);
        q.get(Source.SERVER).addOnCompleteListener(host,task->{
            if(!sheet.isShowing()) return;
            if(!active()){ sheet.dismiss(); return; }
            more.setEnabled(true);
            if(!task.isSuccessful()){
                more.setText(R.string.staff81_retry);
                Toast.makeText(host,R.string.staff81_error,Toast.LENGTH_LONG).show();
                return;
            }
            var page=task.getResult().getDocuments();
            events.addAll(page);
            if(!page.isEmpty()) last=page.get(page.size()-1);
            more.setText(R.string.staff81_more);
            if(page.size()<PAGE) more.setVisibility(android.view.View.GONE);
            filter();
        });
    }

    private String value(DocumentSnapshot d,String key){ return Objects.toString(d.get(key),""); }

    private String summary(DocumentSnapshot d){
        String name=value(d,"name");
        String action=value(d,"action");
        int index=codes.indexOf(action);
        Date date=d.getDate("createdAt");
        return (index<0?action:labels[index])+" • "+(name.isEmpty()?value(d,"memberId"):name)
                +"\n"+(date==null?"":DateFormat.getDateTimeInstance().format(date))+"  "+value(d,"deviceName");
    }

    private void filter(){
        String term=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int index=operation.getSelectedItemPosition();
        visible.clear();
        adapter.setNotifyOnChange(false);
        adapter.clear();
        for(var d:events){
            if(index>0 && !codes.get(index).equals(value(d,"action"))) continue;
            String row=summary(d);
            String fields=row+" "+value(d,"deviceId")+" "+value(d,"previousDevice")+" "+value(d,"memberId")+" "+value(d,"actor");
            if(!fields.toLowerCase(Locale.ROOT).contains(term)) continue;
            visible.add(d);
            adapter.add(row);
        }
        adapter.notifyDataSetChanged();
        status.setText(visible.isEmpty()?host.getString(R.string.staff81_empty):visible.size()+" / "+events.size());
    }

    private void details(DocumentSnapshot d){
        StringBuilder body=new StringBuilder(value(d,"memberId")).append("\n")
                .append(host.getString(R.string.staff81_by)).append("  ").append(value(d,"actor"));
        if(d.contains("deviceId")) body.append("\n").append(value(d,"deviceId")).append("  ").append(value(d,"appVersion"));
        if(!value(d,"previousDevice").isEmpty()) body.append("\n").append(host.getString(R.string.staff81_old))
                .append("  ").append(value(d,"previousDevice"));
        if(d.get("changes") instanceof List<?> && !((List<?>)d.get("changes")).isEmpty()){
            List<?> changes=(List<?>)d.get("changes");
            body.append("\n\n").append(host.getString(R.string.staff81_change));
            for(Object entry:changes) {
                if(!(entry instanceof Map<?,?>)) continue;
                Map<?,?> change=(Map<?,?>)entry;
                body.append("\n").append(change.get("key")).append("\n\u2066").append(Objects.toString(change.get("before"),"—"))
                        .append(" → ").append(Objects.toString(change.get("after"),"—")).append("\u2069");
            }
        }
        new ActionSheet(host).title(summary(d)).setMessage(body).setNegativeButton(R.string.close,null).show();
    }
}
