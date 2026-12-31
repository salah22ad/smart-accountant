package com.hpp.accountantpro.utils;
import android.content.Context;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.FixedAssetCategory;
public final class AssetCategorySeeder {
    private AssetCategorySeeder() {}
    private static Account ensure(AccountDao dao, String code, String name, String type, String nature,
                                  String parentCode, String rootCode, int level, boolean leaf) {
        Account ex = dao.getAccountByCodeSync(code);
        // Never overwrite a historical account or reuse an archived unique code.
        if (ex != null) return ex;
        Account parent = dao.getAccountByCodeSync(parentCode);
        if(parent==null || parent.isDeleted || !parent.isActive || !type.equals(parent.type))return null;
        if(parent.isLeaf){
            if(parent.currentBalance!=0 || dao.countJournalLinesForAccountSync(parent.id)>0)return null;
            parent.isLeaf = false; parent.updatedAt = System.currentTimeMillis(); parent.isSynced = false;
            dao.update(parent);
        }
        Account a = new Account(name, code, type, nature, level, leaf, parent.id);
        a.isSystem = true;
        a.isSynced = false;
        dao.insert(a);
        return a;
    }
    public static void seedSync(Context ctx, AppDatabase db) {
        db.runInTransaction(() -> {
            AccountDao dao = db.accountDao();
            String[][] cats = {
                {"EQUIPMENT","1201","120101","120102","520701","fa_cat_equipment","fa_acc_equipment_contra","fa_acc_equipment_exp"},
                {"FURNITURE","1202","120201","120202","520702","fa_cat_furniture","fa_acc_furniture_contra","fa_acc_furniture_exp"},
                {"VEHICLES","1203","120301","120302","520703","fa_cat_vehicles","fa_acc_vehicles_contra","fa_acc_vehicles_exp"},
                {"BUILDINGS","1204","120401","120402","520704","fa_cat_buildings","fa_acc_buildings_contra","fa_acc_buildings_exp"},
            };
            ensure(dao,"5207",ctx.getString(R.string.fa_acc_dep_group),"EXPENSE","DEBIT","52","5",3,false);
            var ar=new android.content.res.Configuration(ctx.getResources().getConfiguration());
            var en=new android.content.res.Configuration(ar);
            ar.setLocale(new java.util.Locale("ar"));
            en.setLocale(java.util.Locale.ENGLISH);
            var arabic=ctx.createConfigurationContext(ar);
            var english=ctx.createConfigurationContext(en);
            int order=1;
            for (String[] c : cats) {
                String name=ctx.getString(ctx.getResources().getIdentifier(c[5],"string",ctx.getPackageName()));
                String contra=ctx.getString(ctx.getResources().getIdentifier(c[6],"string",ctx.getPackageName()));
                String exp=ctx.getString(ctx.getResources().getIdentifier(c[7],"string",ctx.getPackageName()));
                ensure(dao,c[1],name,"ASSET","DEBIT","12","1",3,false);
                ensure(dao,c[2],name,"ASSET","DEBIT",c[1],"12",4,true);
                ensure(dao,c[3],contra,"ASSET","CREDIT",c[1],"12",4,true);
                ensure(dao,c[4],exp,"EXPENSE","DEBIT","5207","52",4,true);
                FixedAssetCategory fc=new FixedAssetCategory();
                fc.id=c[0]; int title=ctx.getResources().getIdentifier(c[5],"string",ctx.getPackageName()); fc.nameAr=arabic.getString(title); fc.nameEn=english.getString(title); fc.assetCode=c[2]; fc.contraCode=c[3]; fc.expenseCode=c[4];
                fc.sortOrder=order++; fc.isSystem=true;
                db.fixedAssetCategoryDao().insertIgnore(fc);
            }
        });
    }
}
