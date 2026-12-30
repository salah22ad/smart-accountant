package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.view.View;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.AppExecutors;
import android.text.*;
import android.widget.*;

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

    private final EditText search;
    private final Spinner operation;
    private final Button more;
    private final TextView status;
    private final ArrayAdapter<String> adapter;
    private final List<DocumentSnapshot> events=new ArrayList<>(), visible=new ArrayList<>();
    private final List<String> codes=Arrays.asList("","LOGIN","REPLACE","CREATE","UPDATE","DEVICE_REMOVED","DEVICE_DENIED","DEVICE_STALE","REVIEW_APPROVED","REVIEW_REJECTED","REVIEW_STALE");
    private final String[] labels;
    private DocumentSnapshot last;
    private final ProgressBar progress;
    private final Map<String,String> names=new HashMap<>();
    private boolean busy;

    static boolean allowed(User u) {
        return u!=null && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) || u.canManageUsers);
    }

    static void open(Activity host) {
        StaffHistory history=new StaffHistory(host);
        if(history.active()) {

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

        ReportPanel panel=new ReportPanel(host,host.getString(R.string.staff81_title));
        search=panel.views.query;
        search.setHint(R.string.staff81_search);
        operation=new Spinner(host);
        labels=new String[]{host.getString(R.string.staff81_all),host.getString(R.string.staff81_login),
                host.getString(R.string.staff81_replace),host.getString(R.string.staff81_create),host.getString(R.string.staff81_update),host.getString(R.string.device87_removed),host.getString(R.string.device87_denied),host.getString(R.string.device87_closed),host.getString(R.string.ap_yes),host.getString(R.string.ap_no),host.getString(R.string.ap_closed)};
        operation.setAdapter(OperationalDetailActivity.choices(host,Arrays.asList(labels)));
        panel.filters.addView(operation,-1,-2);
        status=panel.views.summary;
        progress=new ProgressBar(host);
        int size=Math.round(36*host.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(size,size);
        params.gravity=android.view.Gravity.CENTER_HORIZONTAL;
        panel.views.getRoot().addView(progress,1,params);
        ListView list=panel.views.records;
        adapter=new ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,new ArrayList<>()){
            @Override public android.view.View getView(int position,android.view.View recycled,android.view.ViewGroup parent){
                return ReportPanel.card(parent,recycled,getItem(position),null);
            }
        };
        list.setAdapter(adapter);
        more=new com.google.android.material.button.MaterialButton(host);
        more.setOnClickListener(v->load());
        panel.views.getRoot().addView(more,-1,-2);
        list.setOnItemClickListener((parent,v,index,id)->{
            int row=index-list.getHeaderViewsCount();
            if(active() && row>=0 && row<visible.size()) details(visible.get(row));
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
        panel.attach(host);
    }

    private void load(){
        if(!active()) { host.finish(); return; }
        if(busy)return;
        busy=true;
        progress.setVisibility(View.VISIBLE);
        status.setText(R.string.staff139_loading);
        more.setEnabled(false);
        more.setText("…");
        Query q=FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("staff_history").orderBy("createdAt",Query.Direction.DESCENDING).limit(PAGE);
        if(last!=null) q=q.startAfter(last);
        q.get(Source.SERVER).addOnCompleteListener(task->{

            if(!active()){ host.finish(); return; }
            if(!task.isSuccessful()){
                endLoading();
                status.setText(R.string.staff81_error);
                more.setText(R.string.staff81_retry);
                Toast.makeText(host,R.string.staff81_error,Toast.LENGTH_LONG).show();
                return;
            }
            var page=task.getResult().getDocuments();
            resolve(page);
        });
    }

    private void endLoading(){
        busy=false;
        progress.setVisibility(View.GONE);
        more.setEnabled(true);
    }

    private void resolve(List<DocumentSnapshot> page){
        Map<String,String> found=new HashMap<>(names);
        Set<String> pending=new HashSet<>();
        for(var d:page){
            String id=value(d,"memberId"), name=value(d,"name").trim();
            if(!id.isEmpty() && !name.isEmpty() && !name.equals(id) && !value(d,"action").startsWith("REVIEW_"))
                found.putIfAbsent(id,name);
            pending.add(id);
            pending.add(value(d,"actor"));
        }
        pending.remove("");
        found.put(uid,Objects.toString(SessionManager.getInstance(host).getCurrentUser().fullName,""));
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                for(String id:pending){
                    var user=db.userDao().getUserByIdSync(id);
                    remember(found,id,id,user==null?null:user.fullName);
                }
                for(var d:page) for(var change:changes(d)){
                    String field=Objects.toString(change.get("key"),"");
                    for(String side:Arrays.asList("before","after")){
                        String id=Objects.toString(change.get(side),"");
                        String key=field+":"+id;
                        if(id.isEmpty() || found.containsKey(key))continue;
                        switch(field){
                            case "defaultBoxId":
                                var box=db.boxDao().getBoxByIdSync(id);
                                remember(found,key,id,box==null?null:box.name);break;
                            case "defaultStoreId":
                                var store=db.storeDao().getStoreByIdSync(id);
                                remember(found,key,id,store==null?null:store.name);break;
                            case "employeeId":
                                var employee=db.employeeDao().getEmployeeByIdSync(id);
                                remember(found,key,id,employee==null?null:employee.fullName);break;
                        }
                    }
                }
            }catch(RuntimeException unavailable){
                android.util.Log.w("StaffHistory","Local directory unavailable");
            }
            host.runOnUiThread(()->{
                if(!active()){host.finish();return;}
                pending.removeIf(id->id.contains("/") || !found.getOrDefault(id,"").isEmpty());
                List<String> ids=new ArrayList<>(pending);
                List<com.google.android.gms.tasks.Task<QuerySnapshot>> reads=new ArrayList<>();
                for(int i=0;i<ids.size();i+=30){
                    reads.add(NotificationHelper.member(company,uid).getParent()
                            .whereIn(FieldPath.documentId(),ids.subList(i,Math.min(i+30,ids.size()))).get(Source.SERVER));
                }
                com.google.android.gms.tasks.Tasks.whenAllComplete(reads).addOnCompleteListener(done->{
                    if(!active()){host.finish();return;}
                    for(var read:reads) if(read.isSuccessful())for(var member:read.getResult())
                        remember(found,member.getId(),member.getId(),member.getString("name"));
                    names.putAll(found);
                    events.addAll(page);
                    if(!page.isEmpty()) last=page.get(page.size()-1);
                    endLoading();
                    more.setText(R.string.staff81_more);
                    if(page.size()<PAGE) more.setVisibility(View.GONE);
                    filter();
                });
            });
        });
    }

    private static void remember(Map<String,String> found,String key,String id,String name){
        if(name!=null && !name.trim().isEmpty() && !id.equals(name.trim()))found.put(key,name.trim());
    }

    private String person(String id,String snapshot){
        String name=snapshot.trim();
        if(name.isEmpty() || name.equals(id))name=names.getOrDefault(id,"").trim();
        return name.isEmpty() || name.equals(id)?host.getString(R.string.staff139_unknown):name;
    }

    private List<Map<?,?>> changes(DocumentSnapshot d){
        List<Map<?,?>> result=new ArrayList<>();
        if(d.get("changes") instanceof List<?>)for(Object entry:(List<?>)d.get("changes"))
            if(entry instanceof Map<?,?>)result.add((Map<?,?>)entry);
        return result;
    }

    private String formatted(String key,Object raw){
        if(raw==null || raw.toString().isEmpty())return "—";
        String v=raw.toString();
        if("role".equals(key)){
            switch(v.toLowerCase(Locale.ROOT)){
                case "owner":return host.getString(R.string.staff139_owner);
                case "admin":return host.getString(R.string.staff139_admin);
                case "accountant":return host.getString(R.string.role_accountant);
                case "store_keeper":return host.getString(R.string.role_store_keeper);
                case "sales_rep":return host.getString(R.string.role_sales_rep);
                case "cashier":return host.getString(R.string.role_cashier);
                case "purchase_rep":return host.getString(R.string.role_purchase_rep);
                case "auditor":return host.getString(R.string.role_auditor);
                default:return host.getString(R.string.staff139_employee);
            }
        }
        if(key.endsWith("Id"))return person(key+":"+v,"");
        if(raw instanceof Boolean || (key.startsWith("can") && ("true".equals(v)||"false".equals(v)))){
            boolean on=Boolean.parseBoolean(v);
            if("isActive".equals(key))return host.getString(on?R.string.staff139_active:R.string.staff139_inactive);
            return host.getString(on?R.string.staff139_on:R.string.staff139_off);
        }
        return v;
    }

    private String changeText(DocumentSnapshot d){
        StringBuilder text=new StringBuilder();
        for(var change:changes(d)){
            String key=Objects.toString(change.get("key"),"");
            text.append("\n\n").append(host.getString(StaffChangeLabels.label(key))).append("\n")
                .append(host.getString(R.string.staff139_diff,formatted(key,change.get("before")),formatted(key,change.get("after"))));
        }
        return text.toString();
    }

    private String value(DocumentSnapshot d,String key){ return Objects.toString(d.get(key),""); }

    private String summary(DocumentSnapshot d){
        String name=value(d,"name");
        String action=value(d,"action");
        int index=codes.indexOf(action);
        Date date=d.getDate("createdAt");
        return (index<0?action:labels[index])+" • "+person(value(d,"memberId"),name)
                +"\n"+host.getString(R.string.staff81_by)+" "+person(value(d,"actor"),value(d,"actorName"))
                +"\n"+(date==null?"":DateFormat.getDateTimeInstance().format(date))+"  "+value(d,"deviceName");
    }

    private void filter(){
        String term=ReportPanel.key(search.getText().toString()).trim();
        int index=operation.getSelectedItemPosition();
        visible.clear();
        adapter.setNotifyOnChange(false);
        adapter.clear();
        for(var d:events){
            if(index>0 && !codes.get(index).equals(value(d,"action"))) continue;
            String row=summary(d);
            String fields=row+" "+value(d,"deviceId")+" "+value(d,"previousDevice")+" "+value(d,"memberId")+" "+value(d,"actor");
            if(!term.isEmpty()) fields+=" "+changeText(d);
            if(!ReportPanel.key(fields).contains(term)) continue;
            visible.add(d);
            adapter.add(row);
        }
        adapter.notifyDataSetChanged();
        if(!busy)status.setText(visible.isEmpty()?host.getString(R.string.staff81_empty):visible.size()+" / "+events.size());
    }

    private void details(DocumentSnapshot d){
        StringBuilder body=new StringBuilder();
        if(d.contains("deviceId")) body.append("\n").append(value(d,"deviceId")).append("  ").append(value(d,"appVersion"));
        if(!value(d,"previousDevice").isEmpty()) body.append("\n").append(host.getString(R.string.staff81_old))
                .append("  ").append(value(d,"previousDevice"));
        String text=changeText(d);
        if(!text.isEmpty())body.append("\n").append(host.getString(R.string.staff81_change)).append(text);
        new ActionSheet(host).title(summary(d)).setMessage(body).setNegativeButton(R.string.close,null).show();
    }
}
