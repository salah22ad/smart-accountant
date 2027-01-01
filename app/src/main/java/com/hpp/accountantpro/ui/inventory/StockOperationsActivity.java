package com.hpp.accountantpro.ui.inventory;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.BaseAdapter;
import android.widget.Toast;
import androidx.lifecycle.LiveData;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.StockMovementDao.OperationRow;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityStockOperationsBinding;
import com.hpp.accountantpro.databinding.ItemStockOperationBinding;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class StockOperationsActivity extends BasicActivity {
    private ActivityStockOperationsBinding view;
    private boolean disposal;
    private String actorId,company,day,storeId;
    private LiveData<List<OperationRow>> source;
    private List<OperationRow> stock=Collections.emptyList();
    private final List<OperationRow> visible=new ArrayList<>();
    private final Rows adapter=new Rows();

    public static boolean allowed(User user,boolean disposal){
        if(user==null || !(user.isSuperAdmin || user.canAccessInventory))return false;
        return disposal ? user.isSuperAdmin || "ADMIN".equals(user.roleCode) : WarehouseTransfer.allowed(user);
    }

    boolean authorized(){
        var actor=SessionManager.getInstance(this).getCurrentUser();
        return !isFinishing() && !isDestroyed() && allowed(actor,disposal)
                && Objects.equals(actorId,actor.id) && Objects.equals(company,NotificationHelper.company(this));
    }

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        disposal=getIntent().getBooleanExtra("disposal",false);
        User actor=SessionManager.getInstance(this).getCurrentUser();
        if(!allowed(actor,disposal)){finish();return;}
        actorId=actor.id;
        company=NotificationHelper.company(this);
        view=ActivityStockOperationsBinding.inflate(getLayoutInflater());
        setContentView(view.getRoot());
        initFloatingToolbar(view.getRoot(),view.topBar.getRoot(),view.topBar.toolbar,
                getString(disposal?R.string.exp_title:R.string.tr_title),R.drawable.ic_back_arrow,null);
        view.rows.setAdapter(adapter);
        view.store.setOnClickListener(v->chooseStore());
        view.rows.setOnItemClickListener((parent,v,index,id)->{
            if(!authorized()){finish();return;}
            if(!NotificationHelper.active(this,company,NotificationHelper.uid())){
                Toast.makeText(this,R.string.op_connect,Toast.LENGTH_LONG).show();
                return;
            }
            var row=visible.get(index);
            if(disposal)new ExpiredInventory(this,row,view.rows).open();
            else WarehouseTransfer.open(this,row,view.rows);
        });
        view.query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){filter();}
        });
    }

    @Override protected void onResume(){
        super.onResume();
        if(view==null || !authorized()){finish();return;}
        String today=StockAuditHelper.stockDay(System.currentTimeMillis()).toString();
        if(today.equals(day))return;
        day=today;
        if(source!=null)source.removeObservers(this);
        source=AppDatabase.getDatabase(this).stockMovementDao().operationRows(day,disposal);
        source.observe(this,rows->{
            if(!authorized()){finish();return;}
            stock=rows;
            if(view.rows.isEnabled())busy(false);
            filter();
        });
    }

    void busy(boolean working){
        view.rows.setEnabled(!working);
        view.store.setEnabled(!working);
        view.loading.setVisibility(working?View.VISIBLE:View.INVISIBLE);
    }

    private void chooseStore(){
        Map<String,String> stores=new LinkedHashMap<>();
        stores.put(null,getString(R.string.sc_filter_all_stores));
        for(var row:stock)stores.put(row.storeId,row.storeName);
        List<String> ids=new ArrayList<>(stores.keySet());
        new ActionSheet(this).title(disposal?R.string.exp_title:R.string.tr_from)
                .setItems(stores.values().toArray(new String[0]),(d,i)->{
                    storeId=ids.get(i);
                    view.store.setText(stores.get(storeId));
                    filter();
                }).show();
    }

    private void filter(){
        String q=view.query.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(var row:stock){
            if(storeId!=null && !storeId.equals(row.storeId))continue;
            if(q.isEmpty() || (row.name+" "+Objects.toString(row.barcode,"")+" "+row.storeName)
                    .toLowerCase(Locale.ROOT).contains(q))visible.add(row);
        }
        view.summary.setText(visible.isEmpty()?getString(R.string.op_empty):
                getString(disposal?R.string.op_expired:R.string.op_transfer,visible.size()));
        adapter.notifyDataSetChanged();
    }

    private final class Rows extends BaseAdapter {
        public int getCount(){return visible.size();}
        public OperationRow getItem(int position){return visible.get(position);}
        public long getItemId(int position){return position;}
        public View getView(int position,View recycled,ViewGroup parent){
            var card=recycled==null?ItemStockOperationBinding.inflate(getLayoutInflater(),parent,false)
                    :ItemStockOperationBinding.bind(recycled);
            var row=getItem(position);
            card.productName.setText(row.name);
            card.warehouse.setText(row.storeName+(row.barcode==null || row.barcode.isEmpty()?"":" • "+row.barcode)
                    +(disposal?"\n"+getString(R.string.op_date,row.firstExpiry):""));
            card.amount.setText(UnitConversionHelper.formatQty(row.quantity)+" "+Objects.toString(row.unitName,""));
            card.amount.setTextColor(getColor(disposal?R.color.error_color:R.color.icon_inventory));
            card.action.setText(disposal?R.string.op_review:R.string.tr_to);
            return card.getRoot();
        }
    }
}
