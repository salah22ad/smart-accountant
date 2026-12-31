package com.hpp.accountantpro.ui.reports;

import android.content.DialogInterface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;

import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.sync.CloudSyncEngine;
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
    private interface Cb{void accept(List<Account> exp,List<Account> con);}

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid)
                && CenterReport.allowed(SessionManager.getInstance(host).getCurrentUser());
    }
    private boolean writable(){
        var u=SessionManager.getInstance(host).getCurrentUser();
        return active() && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) || u.canManageJournals);
    }

    private long stamp;
    void open(){page(false);}
    @SuppressWarnings("unchecked")
    private void page(boolean refresh){
        if(busy || !active())return;
        busy=true;
        host.display(new ProgressBar(host));
        String cursor=cursors.isEmpty()?"":cursors.get(cursors.size()-1);
        AppExecutors.get().io().execute(()->{
            try(var store=new ReportStore(host,company,uid)){
                String key="asset:"+cursor;
                var cached=store.get(key);
                var result=cached;
                long time=store.oldest;
                boolean failed=false;
                if(refresh || cached==null){
                    Map<String,Object> request=new HashMap<>();
                    request.put("companyId",company);
                    request.put("action","list");
                    if(!cursor.isEmpty())request.put("id",cursor);
                    try{
                        var task=FirebaseFunctions.getInstance().getHttpsCallable("manageAssets").call(request);
                        result=(Map<String,Object>)com.google.android.gms.tasks.Tasks.await(task,35,java.util.concurrent.TimeUnit.SECONDS).getData();
                        if(refresh)store.clearAssets();
                        store.put(key,result);
                        time=System.currentTimeMillis();
                    }catch(Exception e){
                        if(e.getCause() instanceof FirebaseFunctionsException &&
                            (((FirebaseFunctionsException)e.getCause()).getCode()==FirebaseFunctionsException.Code.PERMISSION_DENIED ||
                             ((FirebaseFunctionsException)e.getCause()).getCode()==FirebaseFunctionsException.Code.UNAUTHENTICATED)){store.purge();throw e;}
                        if(cached==null)throw e;
                        failed=true;
                    }
                }
                var data=result;
                long updated=time;
                boolean offline=failed;
                host.runOnUiThread(()->{
                    busy=false;
                    if(!active())return;
                    stamp=updated;
                    if(offline)Toast.makeText(host,R.string.local162_failed,Toast.LENGTH_LONG).show();
                    render((List<Map<String,Object>>)data.get("rows"),Boolean.TRUE.equals(data.get("more")));
                });
            }catch(Exception e){
                host.runOnUiThread(()->{busy=false;if(active())OperationalDetailActivity.failed(host,R.string.fa_failed);});
            }
        });
    }

    @SuppressWarnings("unchecked")
    private void call(String action,Map<String,Object> request){

        if(busy || !active() || !writable())return;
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
                        message.contains("Posted")?R.string.fa_accounts_locked:
                        message.contains("Account")?R.string.fa_accounts:
                        message.contains("Duplicate")?R.string.fa_duplicate:
                        message.contains("Future")?R.string.fa_future:R.string.fa_failed;
                Toast.makeText(host,error,Toast.LENGTH_LONG).show();open();
            }else{
                if(action.equals("post"))SyncManager.triggerSyncNow(host);
                Toast.makeText(host,action.equals("updateAccounts")?R.string.fa_accounts_saved:R.string.fa_saved,Toast.LENGTH_SHORT).show();
                cursors.clear();page(true);
            }
        });
    }

    private static long number(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private static String money(long n){return UIHelper.formatSmartAmount(n/100.0);}
    private int dp(int v){return Math.round(v*host.getResources().getDisplayMetrics().density);}
    private int primary(){return ContextCompat.getColor(host,R.color.primary_color);}
    private int secondary(){return ContextCompat.getColor(host,R.color.exec_rep_text_secondary);}

    private void render(List<Map<String,Object>> rows,boolean more){
        LinearLayout root=new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(8),dp(16),dp(8));

        long totalCost=0,totalAcc=0;
        for(var row:rows){totalCost+=number(row,"cost");totalAcc+=number(row,"accumulated");}
        LinearLayout stats=new LinearLayout(host);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.addView(statCard(host.getString(R.string.fa_stat_count),String.valueOf(rows.size())),new LinearLayout.LayoutParams(0,-2,1));
        ((LinearLayout.LayoutParams)stats.getChildAt(0).getLayoutParams()).setMarginEnd(dp(8));
        stats.addView(statCard(host.getString(R.string.fa_stat_cost),money(totalCost)),new LinearLayout.LayoutParams(0,-2,1));
        ((LinearLayout.LayoutParams)stats.getChildAt(1).getLayoutParams()).setMarginEnd(dp(8));
        stats.addView(statCard(host.getString(R.string.fa_stat_book),money(totalCost-totalAcc)),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(stats,new LinearLayout.LayoutParams(-1,-2));

        root.addView(linkText(host.getString(R.string.local162_refresh,
                java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(stamp))),primary(),()->{cursors.clear();page(true);}));
        ScrollView scroll=new ScrollView(host);
        scroll.setFillViewport(true);
        LinearLayout cards=new LinearLayout(host);
        cards.setOrientation(LinearLayout.VERTICAL);
        for(var row:rows) cards.addView(assetCard(row));
        scroll.addView(cards,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bar=new LinearLayout(host);
        bar.setOrientation(LinearLayout.VERTICAL);
        if(!cursors.isEmpty())
            bar.addView(linkText(host.getString(R.string.fa_prev),secondary(),()->{cursors.remove(cursors.size()-1);open();}));
        if(more)
            bar.addView(linkText(host.getString(R.string.fa_more),secondary(),()->{cursors.add((String)rows.get(rows.size()-1).get("id"));open();}));
        if(writable())
            bar.addView(linkText("＋ "+host.getString(R.string.fa_add),primary(),this::form));
        root.addView(bar,new LinearLayout.LayoutParams(-1,-2));

        host.display(root);
    }

    private MaterialCardView statCard(String label,String value){
        MaterialCardView card=new MaterialCardView(host);
        card.setRadius(dp(16)); card.setCardElevation(0);
        card.setStrokeWidth(dp(1)); card.setStrokeColor(ColorUtils.setAlphaComponent(primary(),70));
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(12),dp(12),dp(12),dp(12));
        TextView l=new TextView(host); l.setText(label); l.setTextSize(11); l.setTextColor(secondary());
        TextView v=new TextView(host); v.setText(value); v.setTextSize(16);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); v.setTextColor(primary());
        box.addView(l); box.addView(v);
        card.addView(box,new FrameLayout.LayoutParams(-1,-2));
        return card;
    }

    private MaterialCardView assetCard(Map<String,Object> row){
        long cost=number(row,"cost"),acc=number(row,"accumulated");
        boolean postable=writable() && row.get("next")!=null && number(row,"date")<=System.currentTimeMillis();
        MaterialCardView card=new MaterialCardView(host);
        card.setRadius(dp(18)); card.setCardElevation(0);
        card.setStrokeWidth(dp(1)); card.setStrokeColor(ColorUtils.setAlphaComponent(primary(),50));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(12);
        card.setLayoutParams(lp);
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16),dp(14),dp(16),dp(14));

        LinearLayout head=new LinearLayout(host); head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name=new TextView(host); name.setText(String.valueOf(row.get("name")));
        name.setTextSize(16); name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        if(writable()){
            TextView pen=new TextView(host); pen.setText("✎"); pen.setTextSize(16);
            pen.setTextColor(primary()); pen.setPadding(dp(8),0,dp(8),0);
            pen.setContentDescription(host.getString(R.string.fa_edit_accounts));
            pen.setOnClickListener(v->accountsEditor(row));
            head.addView(pen);
        }
        TextView start=new TextView(host); start.setText(String.valueOf(row.get("start")));
        start.setTextSize(12); start.setTextColor(secondary());
        head.addView(start);
        box.addView(head);

        TextView sub=new TextView(host);
        sub.setText(row.get("id")+"  ·  "+row.get("posted")+" / "+row.get("life"));
        sub.setTextSize(12); sub.setTextColor(secondary()); sub.setPadding(0,dp(2),0,0);
        box.addView(sub);

        View div=new View(host); div.setBackgroundColor(ColorUtils.setAlphaComponent(secondary(),60));
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(-1,dp(1)); dlp.topMargin=dp(10); dlp.bottomMargin=dp(10);
        box.addView(div,dlp);

        LinearLayout grid=new LinearLayout(host); grid.setOrientation(LinearLayout.VERTICAL);
        pairRow(grid,host.getString(R.string.fa_lbl_cost),money(cost),0,
                host.getString(R.string.fa_lbl_acc),money(acc),0);
        pairRow(grid,host.getString(R.string.fa_lbl_book),money(cost-acc),primary(),
                host.getString(R.string.fa_lbl_residual),money(number(row,"residual")),0);
        box.addView(grid);

        LinearLayout foot=new LinearLayout(host); foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams flp=new LinearLayout.LayoutParams(-1,-2); flp.topMargin=dp(10);
        TextView next=new TextView(host); next.setTextSize(13);
        if(row.get("next")==null){ next.setText(host.getString(R.string.fa_done)); next.setTextColor(secondary()); }
        else{
            next.setText(host.getString(R.string.fa_next,row.get("next"),money(number(row,"amount"))));
            next.setTextColor(postable?primary():secondary());
        }
        foot.addView(next,new LinearLayout.LayoutParams(0,-2,1));
        if(postable){
            MaterialButton post=new MaterialButton(host);
            post.setText(R.string.fa_post); post.setTextSize(12);
            post.setInsetTop(0); post.setInsetBottom(0);
            post.setOnClickListener(v->postConfirm(row));
            foot.addView(post);
        }
        box.addView(foot,flp);
        if(row.get("next")!=null && !postable && writable()){
            TextView fut=new TextView(host); fut.setText(R.string.fa_future);
            fut.setTextSize(11); fut.setTextColor(secondary()); fut.setPadding(0,dp(4),0,0);
            box.addView(fut);
        }
        card.addView(box,new FrameLayout.LayoutParams(-1,-2));
        return card;
    }

    private void pairRow(LinearLayout grid,String l1,String v1,int c1,String l2,String v2,int c2){
        LinearLayout row=new LinearLayout(host); row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(cell(l1,v1,c1),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(cell(l2,v2,c2),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=dp(6);
        grid.addView(row,lp);
    }
    private LinearLayout cell(String label,String value,int color){
        LinearLayout c=new LinearLayout(host); c.setOrientation(LinearLayout.VERTICAL);
        TextView l=new TextView(host); l.setText(label); l.setTextSize(11); l.setTextColor(secondary());
        TextView v=new TextView(host); v.setText(value); v.setTextSize(14);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        if(color!=0) v.setTextColor(color);
        c.addView(l); c.addView(v);
        return c;
    }
    private TextView linkText(String text,int color,Runnable action){
        TextView t=new TextView(host); t.setText(text); t.setTextSize(14);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); t.setPadding(dp(12),dp(14),dp(12),dp(14));
        t.setOnClickListener(v->{if(active())action.run();});
        return t;
    }

    private void postConfirm(Map<String,Object> row){
        new ActionSheet(host).title(R.string.fa_post)
                .setMessage(host.getString(R.string.fa_post_confirm,row.get("next"),money(number(row,"amount"))))
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.fa_post,(d,w)->{
                    Map<String,Object> data=new HashMap<>();
                    data.put("id",row.get("id")); data.put("month",row.get("next")); data.put("amount",row.get("amount"));
                    call("post",data);
                }).show();
    }

    private void loadAccounts(Cb cb){
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            List<Account> all=AppDatabase.getDatabase(host).accountDao().getAllAccountsFullSync();
            List<Account> exp=new ArrayList<>(),con=new ArrayList<>();
            if(all!=null)for(Account a:all){
                if(a==null||a.isDeleted||!a.isActive||!a.isLeaf||a.code==null)continue;
                if(a.code.startsWith("52")&&"EXPENSE".equals(a.type)&&"DEBIT".equals(a.nature))exp.add(a);
                if(a.code.startsWith("12")&&"ASSET".equals(a.type)&&"CREDIT".equals(a.nature)&&!"1201".equals(a.code))con.add(a);
            }
            exp.sort((a,b)->a.code.compareTo(b.code));
            con.sort((a,b)->a.code.compareTo(b.code));
            host.runOnUiThread(()->{if(active())cb.accept(exp,con);});
        });
    }

    private void accountsEditor(Map<String,Object> row){
        if(!writable())return;
        loadAccounts((exp,con)->{
            String curExp=String.valueOf(((Map<?,?>)row.get("debit")).get("accountCode"));
            String curCon=String.valueOf(((Map<?,?>)row.get("credit")).get("accountCode"));
            boolean locked=number(row,"posted")>0 || row.get("openingEntryId")!=null;
            LinearLayout body=new LinearLayout(host);
            body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(4),dp(4),dp(4),dp(4));
            AutoCompleteTextView ae=dropdown(body,host.getString(R.string.fa_expense),exp,curExp);
            AutoCompleteTextView ac=dropdown(body,host.getString(R.string.fa_contra),con,curCon);
            TextView hint=new TextView(host);
            hint.setText(locked?R.string.fa_accounts_locked:R.string.fa_edit_accounts_hint);
            hint.setTextSize(11); hint.setTextColor(secondary()); hint.setPadding(0,dp(8),0,0);
            body.addView(hint);
            if(locked){ae.setEnabled(false);ac.setEnabled(false);}
            var sheet=new ActionSheet(host).title(R.string.fa_edit_accounts)
                    .setView(body).setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.fa_save,null);
            if(locked) sheet.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
            else sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
                String e=codeOf(ae,exp,""),c=codeOf(ac,con,"");
                if(!e.matches("52[0-9]+")||!c.matches("12[0-9]+")||c.equals("1201")){
                    Toast.makeText(host,R.string.fa_invalid,Toast.LENGTH_LONG).show();return;
                }
                Map<String,Object> data=new HashMap<>();
                data.put("id",row.get("id")); data.put("expense",e); data.put("contra",c);
                sheet.dismiss();
                submitAccounts("updateAccounts",data);
            });
            sheet.show();
        });
    }

    private AutoCompleteTextView dropdown(LinearLayout parent,String label,List<Account> opts,String current){
        TextView l=new TextView(host); l.setText(label); l.setTextSize(12); l.setTextColor(secondary());
        parent.addView(l);
        AutoCompleteTextView act=new AutoCompleteTextView(host); act.setTextSize(13); act.setThreshold(1);
        List<String> labels=new ArrayList<>(); String sel=current;
        for(Account a:opts){String lb=a.code+" · "+a.name;labels.add(lb);if(a.code.equals(current))sel=lb;}
        act.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_dropdown_item_1line,labels));
        act.setText(sel,false);
        act.setKeyListener(null);
        act.setOnClickListener(v->act.showDropDown());
        parent.addView(act,new LinearLayout.LayoutParams(-1,-2));
        return act;
    }
    private String codeOf(AutoCompleteTextView act,List<Account> opts,String fallback){
        String t=NumericInputHelper.toAsciiDigits(act.getText().toString()).trim();
        for(Account a:opts) if(NumericInputHelper.toAsciiDigits(a.code+" · "+a.name).trim().equals(t)) return a.code;
        return fallback;
    }

    private void form(){
        if(!writable())return;
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
            if(!active())return;
            com.hpp.accountantpro.utils.AssetCategorySeeder.seedSync(host,AppDatabase.getDatabase(host));
            List<com.hpp.accountantpro.data.entities.FixedAssetCategory> cats=
                    AppDatabase.getDatabase(host).fixedAssetCategoryDao().allSync();
            List<Account> all=AppDatabase.getDatabase(host).accountDao().getAllAccountsFullSync();
            List<Account> exp=new ArrayList<>(),con=new ArrayList<>();
            if(all!=null)for(Account a:all){
                if(a==null||a.isDeleted||!a.isActive||!a.isLeaf||a.code==null)continue;
                if(a.code.startsWith("52")&&"EXPENSE".equals(a.type)&&"DEBIT".equals(a.nature))exp.add(a);
                if(a.code.startsWith("12")&&"ASSET".equals(a.type)&&"CREDIT".equals(a.nature)&&!"1201".equals(a.code))con.add(a);
            }
            exp.sort((a,b)->a.code.compareTo(b.code));
            con.sort((a,b)->a.code.compareTo(b.code));
            cats.removeIf(c->all.stream().noneMatch(a->c.assetCode.equals(a.code) && !a.isDeleted && a.isActive && a.isLeaf
                    && "ASSET".equals(a.type) && "DEBIT".equals(a.nature)));
            if(cats.isEmpty())throw new IllegalStateException();
            host.runOnUiThread(()->{if(active())buildForm(cats,exp,con);});
            }catch(RuntimeException invalid){
                host.runOnUiThread(()->{if(active()){Toast.makeText(host,R.string.fa_accounts,Toast.LENGTH_LONG).show();open();}});
            }
        });
    }

    private EditText field(String hint,int inputType){
        EditText e=new EditText(host); e.setId(View.generateViewId()); e.setHint(hint);
        if(inputType!=0)e.setInputType(inputType); e.setTextSize(14); return e;
    }
    private void labeled(LinearLayout parent,String label,View f){
        TextView l=new TextView(host); l.setText(label); l.setTextSize(12); l.setTextColor(secondary());
        l.setLabelFor(f.getId()); parent.addView(l); parent.addView(f,new LinearLayout.LayoutParams(-1,-2));
    }
    private LinearLayout halfRow(LinearLayout parent){
        LinearLayout r=new LinearLayout(host); r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(6);
        parent.addView(r,lp); return r;
    }
    private LinearLayout half(LinearLayout row){
        LinearLayout c=new LinearLayout(host); c.setOrientation(LinearLayout.VERTICAL);
        row.addView(c,new LinearLayout.LayoutParams(0,-2,1)); return c;
    }

    private void buildForm(List<com.hpp.accountantpro.data.entities.FixedAssetCategory> cats,
                           List<Account> exp,List<Account> con){
        boolean ar=!"en".equals(com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(host));
        LinearLayout body=new LinearLayout(host); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(4),dp(4),dp(4),dp(4));
        EditText name=field(host.getString(R.string.fa_name),0);
        labeled(body,host.getString(R.string.fa_name),name);
        LinearLayout r1=halfRow(body);
        LinearLayout cId=half(r1),cMonth=half(r1);
        ((LinearLayout.LayoutParams)cMonth.getLayoutParams()).setMarginStart(dp(8));
        EditText id=field(host.getString(R.string.fa_code),0); labeled(cId,host.getString(R.string.fa_code),id);
        EditText month=field(host.getString(R.string.fa_start),0); month.setFocusable(false);
        month.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_my_calendar,0,0,0);
        month.setOnClickListener(v->MonthPicker.show(host,month,R.string.first_month134));
        labeled(cMonth,host.getString(R.string.fa_start),month);
        LinearLayout r2=halfRow(body);
        LinearLayout cCost=half(r2),cRes=half(r2);
        ((LinearLayout.LayoutParams)cRes.getLayoutParams()).setMarginStart(dp(8));
        EditText cost=field(host.getString(R.string.fa_cost),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        labeled(cCost,host.getString(R.string.fa_cost),cost);
        EditText residual=field(host.getString(R.string.fa_residual),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        labeled(cRes,host.getString(R.string.fa_residual),residual);
        LinearLayout r3=halfRow(body);
        LinearLayout cLife=half(r3),cCat=half(r3);
        ((LinearLayout.LayoutParams)cCat.getLayoutParams()).setMarginStart(dp(8));
        EditText life=field(host.getString(R.string.fa_life),InputType.TYPE_CLASS_NUMBER);
        labeled(cLife,host.getString(R.string.fa_life),life);
        AutoCompleteTextView actCat=new AutoCompleteTextView(host); actCat.setTextSize(13); actCat.setThreshold(1);
        List<String> catLabels=new ArrayList<>();
        for(var c:cats) catLabels.add(ar?c.nameAr:c.nameEn);
        actCat.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_dropdown_item_1line,catLabels));
        actCat.setKeyListener(null);
        actCat.setOnClickListener(v->actCat.showDropDown());
        if(!catLabels.isEmpty())actCat.setText(catLabels.get(0),false);
        labeled(cCat,host.getString(R.string.fa_category),actCat);

        TextView advToggle=new TextView(host); advToggle.setText(R.string.fa_advanced);
        advToggle.setTextSize(13); advToggle.setTextColor(primary()); advToggle.setPadding(0,dp(10),0,dp(4));
        body.addView(advToggle);
        LinearLayout adv=new LinearLayout(host); adv.setOrientation(LinearLayout.VERTICAL);
        adv.setVisibility(View.GONE); body.addView(adv);
        AutoCompleteTextView ae=dropdown(adv,host.getString(R.string.fa_expense),exp,"520701");
        AutoCompleteTextView ac=dropdown(adv,host.getString(R.string.fa_contra),con,"120102");
        TextView assetLbl=new TextView(host); assetLbl.setTextSize(12); assetLbl.setTextColor(secondary());
        adv.addView(assetLbl);
        advToggle.setOnClickListener(v->{
            boolean show=adv.getVisibility()!=View.VISIBLE;
            adv.setVisibility(show?View.VISIBLE:View.GONE);
            advToggle.setText(show?R.string.fa_advanced_hide:R.string.fa_advanced);
        });
        Runnable syncCodes=()->{
            int idx=catLabels.indexOf(actCat.getText().toString());
            if(idx<0||idx>=cats.size())return;
            var c=cats.get(idx);
            ae.setText(labelFor(exp,c.expenseCode),false); ac.setText(labelFor(con,c.contraCode),false);
            assetLbl.setText(host.getString(R.string.fa_asset_account)+": "+c.assetCode);
        };
        actCat.setOnItemClickListener((p,v,pos,which)->syncCodes.run());
        syncCodes.run();

        var sheet=new ActionSheet(host).title(R.string.fa_add)
                .setView(body).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.register107,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String sId=NumericInputHelper.toAsciiDigits(id.getText().toString()).trim();
            String sName=name.getText().toString().trim();
            String sMonth=NumericInputHelper.toAsciiDigits(month.getText().toString()).trim();
            String sCost=NumericInputHelper.toAsciiDigits(cost.getText().toString()).trim().replace('٫','.');
            String sRes=NumericInputHelper.toAsciiDigits(residual.getText().toString()).trim().replace('٫','.');
            String sLife=NumericInputHelper.toAsciiDigits(life.getText().toString()).trim();
        String expCode=codeOf(ae,exp,"");
        String conCode=codeOf(ac,con,"");
        Account expAcc=null,conAcc=null;
        for(Account a:exp) if(a.code!=null&&a.code.equals(expCode)) expAcc=a;
        for(Account a:con) if(a.code!=null&&a.code.equals(conCode)) conAcc=a;
        if(expAcc==null||conAcc==null||"1201".equals(conCode)){
            Toast.makeText(host,R.string.fa_pick_accounts,Toast.LENGTH_LONG).show();return;
        }
            Map<String,Object> data=new HashMap<>();
            try{
                long c=PayrollMath.cents(sCost),res=PayrollMath.cents(sRes);
                int lf=Integer.parseInt(sLife);
                if(!sId.matches("[a-zA-Z0-9_-]{1,100}")||sName.isEmpty()||sName.length()>100||
                        !sMonth.matches("20[0-9]{2}-(0[1-9]|1[012])")||lf<1||lf>1200||c-res<lf||
                        !expCode.matches("52[0-9]+")||!conCode.matches("12[0-9]+")||conCode.equals("1201"))
                    throw new IllegalArgumentException();
                data.put("id",sId);data.put("name",sName);data.put("start",sMonth);
                data.put("cost",c);data.put("residual",res);data.put("life",lf);
                int category=catLabels.indexOf(actCat.getText().toString());
                if(category<0)throw new IllegalArgumentException();
                data.put("assetAccount",cats.get(category).assetCode);
                data.put("expense",expCode);data.put("contra",conCode);
            }catch(IllegalArgumentException e){
                Toast.makeText(host,R.string.fa_invalid,Toast.LENGTH_LONG).show();return;
            }
            sheet.dismiss();
            submitAccounts("register",data);
        });
        sheet.show();
    }

    private void submitAccounts(String action,Map<String,Object> data){
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            boolean ok=false;
            try{
                if(!active())return;
                var dao=AppDatabase.getDatabase(host).accountDao();
                boolean pending=false;
                for(String key:new String[]{"expense","contra","assetAccount"}){
                    if(!data.containsKey(key))continue;
                    var account=dao.getAccountByCodeSync((String)data.get(key));
                    if(account==null || !account.isLeaf || !account.isActive || account.isDeleted)
                        throw new IllegalStateException();
                    pending|=!account.isSynced;
                }
                ok=!pending || CloudSyncEngine.syncNowSync(host);
            }catch(RuntimeException ignored){ok=false;}
            boolean ready=ok;
            host.runOnUiThread(()->{
                if(!active())return;
                if(!ready){Toast.makeText(host,R.string.fa_sync_needed,Toast.LENGTH_LONG).show();open();return;}
                call(action,data);
            });
        });
    }
    private String labelFor(List<Account> opts,String code){
        for(Account a:opts) if(a.code!=null&&a.code.equals(code)) return a.code+" · "+a.name;
        return code;
    }
}
