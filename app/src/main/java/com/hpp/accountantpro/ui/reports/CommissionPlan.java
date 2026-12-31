package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.CommissionBase;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.BooleanSupplier;

final class CommissionPlan {
    private static final ZoneId ZONE=ZoneId.of("Asia/Aden");
    private static final String[] KEYS={"GROSS","NET","PROFIT","COLLECTED","PRODUCT"};
    private static final int[] LABELS={R.string.com84_gross,R.string.com84_net,R.string.pc_profit,
            R.string.c145_cash,R.string.c145_product};

    static DocumentReference ref(String company,String employee){
        return FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("commission_plans").document(employee);
    }

    static class Proposal {
        final String amount,description;
        Proposal(String amount,String description){this.amount=amount;this.description=description;}
    }

    static Proposal unavailable(Activity host){
        return new Proposal(null,host.getString(R.string.c145_missing));
    }

    private static long start(YearMonth month){
        return month.atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
    }

    private static BigDecimal calculate(AppDatabase db,YearMonth month,CommissionBase row,int basis,String rate,String product){
        double value;
        switch(basis){
            case 0:value=row.sales;break;
            case 1:value=row.sales-row.refunds;break;
            case 2:if(row.grossProfit==null)return null;
                value=row.grossProfit;break;
            case 3:value=db.reportsDao().collectedBase(row.seller,start(month),start(month.plusMonths(1)));break;
            case 4:value=db.reportsDao().productBase(row.seller,product,start(month),start(month.plusMonths(1)));break;
            default:return null;
        }
        return CommissionMath.estimate(value,0,false,rate);
    }

    static Proposal propose(Activity host,YearMonth month,String employee,DocumentSnapshot plan){
        if(!plan.exists())return null;
        try{
            if(YearMonth.parse(plan.getString("month")).isAfter(month))return null;
            var db=AppDatabase.getDatabase(host.getApplicationContext());
            String seller=plan.getString("seller");
            var user=db.userDao().getUserByIdSync(seller);
            if(user==null || user.isDeleted || !employee.equals(user.employeeId))return unavailable(host);
            int basis=Arrays.asList(KEYS).indexOf(plan.getString("basis"));
            String rate=BigDecimal.valueOf(plan.getLong("rate"),6).stripTrailingZeros().toPlainString();
            String product=plan.getString("product");
            String label=host.getString(LABELS[basis]);
            if(basis==4)label+=" • "+db.productDao().getProductByIdSync(product).name;
            for(var row:db.reportsDao().commissionBases(start(month),start(month.plusMonths(1)))){
                if(!seller.equals(row.seller))continue;
                BigDecimal amount=calculate(db,month,row,basis,rate,product);
                if(amount==null)return unavailable(host);
                return new Proposal(amount.toPlainString(),host.getString(R.string.c145_proposal,label,rate));
            }
            return new Proposal("0.00",host.getString(R.string.c145_proposal,label,rate));
        }catch(RuntimeException invalid){return unavailable(host);}
    }

    static void open(Activity host,String company,YearMonth month,CommissionBase row,BooleanSupplier active){
        LinearLayout form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        RadioGroup group=new RadioGroup(host);
        String[] amounts={UIHelper.formatSmartAmount(row.sales),UIHelper.formatSmartAmount(row.sales-row.refunds),
                row.grossProfit==null?"—":UIHelper.formatSmartAmount(row.grossProfit),"",""};
        for(int i=0;i<KEYS.length;i++){
            RadioButton button=new RadioButton(host);
            button.setId(View.generateViewId());
            button.setText(host.getString(LABELS[i])+"  "+amounts[i]);
            button.setEnabled(i!=2 || row.grossProfit!=null);
            group.addView(button);
        }
        group.check(group.getChildAt(1).getId());
        form.addView(group);
        EditText barcode=new EditText(host),rate=new EditText(host);
        barcode.setHint(R.string.c145_code);
        barcode.setVisibility(View.GONE);
        form.addView(barcode);
        rate.setHint(R.string.com84_rate);
        rate.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(rate);
        TextView result=new TextView(host);
        result.setTextSize(18);
        form.addView(result);
        boolean manage=PayrollSheet.allowed(SessionManager.getInstance(host).getCurrentUser())
                && company!=null && !company.isEmpty();
        ActionSheet sheet=new ActionSheet(host).title(month+" • "+(row.name==null||row.name.equals(row.seller)?
                host.getString(R.string.staff139_unknown):row.name)).setMessage(host.getString(manage?R.string.c145_note:R.string.com84_note))
                .setView(form).setPositiveButton(R.string.c145_calc,null).setNegativeButton(R.string.close,null);
        if(manage)sheet.setNeutralButton(R.string.c145_save,null);
        Button calc=sheet.getButton(DialogInterface.BUTTON_POSITIVE);
        Button save=manage?sheet.getButton(DialogInterface.BUTTON_NEUTRAL):null;
        if(manage)save.setVisibility(View.GONE);
        Runnable clear=()->{result.setText("");if(manage)save.setVisibility(View.GONE);};
        group.setOnCheckedChangeListener((g,id)->{
            barcode.setVisibility(id==g.getChildAt(4).getId()?View.VISIBLE:View.GONE);
            clear.run();
        });
        android.text.TextWatcher watcher=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int n,int m){}
            public void onTextChanged(CharSequence s,int i,int n,int m){clear.run();}
            public void afterTextChanged(android.text.Editable s){}
        };
        rate.addTextChangedListener(watcher);
        barcode.addTextChangedListener(watcher);
        calc.setOnClickListener(v->{
            clear.run();
            String raw=NumericInputHelper.toAsciiDigits(rate.getText().toString()).trim().replace(',','.');
            if(CommissionMath.estimate(0,0,false,raw)==null){rate.setError(host.getString(R.string.com84_invalid));return;}
            int basis=group.indexOfChild(group.findViewById(group.getCheckedRadioButtonId()));
            String code=NumericInputHelper.toAsciiDigits(barcode.getText().toString()).trim();
            calc.setEnabled(false);
            AppExecutors.get().io().execute(()->{
                try{
                    var db=AppDatabase.getDatabase(host.getApplicationContext());
                    var product=basis==4?db.productDao().getProductByBarcodeSync(code):null;
                    if(basis==4 && (code.isEmpty() || product==null))throw new IllegalArgumentException();
                    String pid=product==null?"":product.id;
                    var amount=calculate(db,month,row,basis,raw,pid);
                    if(amount==null)throw new IllegalArgumentException();
                    host.runOnUiThread(()->{
                        if(!active.getAsBoolean() || !sheet.isShowing())return;
                        calc.setEnabled(true);
                        if(group.getChildAt(basis).getId()!=group.getCheckedRadioButtonId()
                                || !raw.equals(NumericInputHelper.toAsciiDigits(rate.getText().toString()).trim().replace(',','.'))
                                || !code.equals(NumericInputHelper.toAsciiDigits(barcode.getText().toString()).trim()))return;
                        result.setText((product==null?"":product.name+" • ")+host.getString(R.string.com84_estimate)+" "+amount.toPlainString());
                        if(!manage)return;
                        if(row.employee==null || row.employee.trim().isEmpty()){
                            result.append("\n"+host.getString(R.string.c145_link));return;
                        }
                        save.setVisibility(View.VISIBLE);
                        save.setOnClickListener(button->{
                            if(!active.getAsBoolean() || !PayrollSheet.allowed(SessionManager.getInstance(host).getCurrentUser()))return;
                            button.setEnabled(false);
                            Map<String,Object> rule=new HashMap<>();
                            rule.put("seller",row.seller);rule.put("month",month.toString());
                            rule.put("rate",new BigDecimal(raw).movePointRight(6).longValueExact());
                            rule.put("basis",KEYS[basis]);rule.put("product",pid);
                            rule.put("author",NotificationHelper.uid());rule.put("updatedAt",FieldValue.serverTimestamp());
                            ref(company,row.employee).set(rule).addOnCompleteListener(task->{
                                if(!active.getAsBoolean())return;
                                button.setEnabled(true);
                                if(task.isSuccessful())sheet.dismiss();
                                Toast.makeText(host,task.isSuccessful()?R.string.c145_done:R.string.com84_error,Toast.LENGTH_LONG).show();
                            });
                        });
                    });
                }catch(RuntimeException invalid){
                    host.runOnUiThread(()->{calc.setEnabled(true);result.setText(R.string.c145_missing);});
                }
            });
        });
        sheet.show();
    }
}
