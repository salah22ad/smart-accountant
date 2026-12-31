package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.res.Configuration;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.FixedAssetCategory;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.IntFunction;

public final class AssetCategorySeeder {
    private AssetCategorySeeder() {}

    private static final String[] IDS={"EQUIPMENT","FURNITURE","VEHICLES","BUILDINGS"};
    private static final int[] TITLES={R.string.fa_cat_equipment,R.string.fa_cat_furniture,
            R.string.fa_cat_vehicles,R.string.fa_cat_buildings};
    private static final int[] CONTRA={R.string.fa_acc_equipment_contra,R.string.fa_acc_furniture_contra,
            R.string.fa_acc_vehicles_contra,R.string.fa_acc_buildings_contra};
    private static final int[] EXPENSE={R.string.fa_acc_equipment_exp,R.string.fa_acc_furniture_exp,
            R.string.fa_acc_vehicles_exp,R.string.fa_acc_buildings_exp};

    public static final class Result {
        public int inserted;
        public final Set<String> conflicts=new LinkedHashSet<>();
    }

    public static void labels(Map<String,Integer> defaults){
        defaults.put("5207",R.string.fa_acc_dep_group);
        for(int i=0;i<IDS.length;i++){
            String group="120"+(i+1);
            if(i!=0)defaults.put(group,TITLES[i]);
            defaults.put(group+"01",TITLES[i]);
            defaults.put(group+"02",CONTRA[i]);
            defaults.put("52070"+(i+1),EXPENSE[i]);
        }
    }

    private static Account ensure(AccountDao dao,Result result,String code,String name,String type,
                                  String nature,Account parent,boolean leaf){
        if(parent==null)return null;
        Account old=dao.getAccountByCodeSync(code);
        if(old!=null){
            if(old.isDeleted || !old.isActive || !type.equals(old.type) || !nature.equals(old.nature)
                    || !parent.id.equals(old.parentId) || old.level!=code.length()/2+1 || (leaf && !old.isLeaf)){
                result.conflicts.add(code);
                return null;
            }
            if(!leaf && old.isLeaf){
                // Only the original equipment leaf may be promoted, never a user-created leaf.
                if(!"1201".equals(code) || !old.isSystem || old.currentBalance!=0 ||
                        dao.countJournalLinesForAccountSync(old.id)>0){
                    result.conflicts.add(code);
                    return null;
                }
                old.isLeaf=false;
                old.updatedAt=System.currentTimeMillis();
                old.isSynced=false;
                dao.update(old);
            }
            return old;
        }
        Account a=new Account(name,code,type,nature,code.length()/2+1,leaf,parent.id);
        // Independent devices restoring the same chart must create the same remote document.
        a.id=UUID.nameUUIDFromBytes(("asset-account:"+parent.id+":"+code).getBytes(StandardCharsets.UTF_8)).toString();
        a.isSystem=true;
        a.isSynced=false;
        dao.insert(a);
        result.inserted++;
        return a;
    }

    private static Account root(AccountDao dao,Result result,String code,String type,String name){
        Account a=dao.getAccountByCodeSync(code);
        if(a==null){
            Account top=dao.getAccountByCodeSync(code.substring(0,1));
            if(top!=null && top.isActive && !top.isDeleted && !top.isLeaf && top.level==1
                    && type.equals(top.type) && "DEBIT".equals(top.nature))
                return ensure(dao,result,code,name,type,"DEBIT",top,false);
        }
        // Restored charts may have a default level of 3. Do not rewrite existing references.
        if(a!=null && a.isActive && !a.isDeleted && type.equals(a.type) && "DEBIT".equals(a.nature)){
            if(!a.isLeaf)return a;
            if(a.isSystem && a.currentBalance==0 && dao.countJournalLinesForAccountSync(a.id)==0
                    && dao.countBoxesForAccountSync(a.id)==0 && dao.countPartnersForAccountSync(a.id)==0
                    && dao.countEmployeesForAccountSync(a.id)==0 && dao.countVouchersForAccountSync(a.id)==0){
                a.isLeaf=false;
                a.isSynced=false;
                a.updatedAt=System.currentTimeMillis();
                dao.update(a);
                return a;
            }
        }
        result.conflicts.add(code);
        return null;
    }

    static Result accounts(AccountDao dao,IntFunction<String> text){
        Result result=new Result();
        Account assets=root(dao,result,"12","ASSET",text.apply(R.string.seed_acc_fixed_assets));
        Account expenses=root(dao,result,"52","EXPENSE",text.apply(R.string.seed_acc_admin_expenses));
        Account dep=ensure(dao,result,"5207",text.apply(R.string.fa_acc_dep_group),"EXPENSE","DEBIT",expenses,false);
        for(int i=0;i<IDS.length;i++){
            String code="120"+(i+1);
            String name=text.apply(TITLES[i]);
            Account group=ensure(dao,result,code,name,"ASSET","DEBIT",assets,false);
            ensure(dao,result,code+"01",name,"ASSET","DEBIT",group,true);
            ensure(dao,result,code+"02",text.apply(CONTRA[i]),"ASSET","CREDIT",group,true);
            ensure(dao,result,"52070"+(i+1),text.apply(EXPENSE[i]),"EXPENSE","DEBIT",dep,true);
        }
        return result;
    }

    public static Result seedSync(Context ctx,AppDatabase db){
        Configuration ar=new Configuration(ctx.getResources().getConfiguration());
        Configuration en=new Configuration(ar);
        ar.setLocale(new Locale("ar"));
        en.setLocale(Locale.ENGLISH);
        Context arabic=ctx.createConfigurationContext(ar),english=ctx.createConfigurationContext(en);
        return db.runInTransaction((java.util.concurrent.Callable<Result>)()->{
            Result result=accounts(db.accountDao(),ctx::getString);
            db.fixedAssetCategoryDao().normalizeBuildingTitle();
            for(String code:new String[]{"1204","120401","120402","520704"}){
                Account a=db.accountDao().getAccountByCodeSync(code);
                String old=("120402".equals(code)?"مجمع إهلاك ":"520704".equals(code)?"مصروف إهلاك ":"")+"مبانٍ وإنشاءات";
                if(a!=null && a.isSystem && !a.isDeleted && old.equals(a.name)){
                    a.name=old.replace("مبانٍ","مباني");
                    a.updatedAt=System.currentTimeMillis();
                    a.isSynced=false;
                    db.accountDao().update(a);
                }
            }
            for(int i=0;i<IDS.length;i++){
                FixedAssetCategory fc=new FixedAssetCategory();
                fc.id=IDS[i];
                fc.nameAr=arabic.getString(TITLES[i]);
                fc.nameEn=english.getString(TITLES[i]);
                fc.assetCode="120"+(i+1)+"01";
                fc.contraCode="120"+(i+1)+"02";
                fc.expenseCode="52070"+(i+1);
                fc.sortOrder=i+1;
                fc.isSystem=true;
                db.fixedAssetCategoryDao().insertIgnore(fc);
            }
            return result;
        });
    }
}
