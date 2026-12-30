package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.view.View;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.dao.ReportsDao.CountLine;
import com.hpp.accountantpro.utils.PrefsManager;
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import static com.hpp.accountantpro.ui.reports.StockCountReport.*;

final class StockCountPdf {
    private static final int GREEN=0xff006650;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Activity host;
    private final int width,height;
    private final boolean rtl;
    private final String shop,time,user;
    private final String filter;
    private final Map<CountLine,List<String>> dates;
    private Canvas canvas;
    private int y;

    private StockCountPdf(Activity host,Date date,String user,String filter,Map<CountLine,List<String>> dates){
        this.filter=filter;
        this.dates=dates;
        this.host=host;
        this.user=user;
        var prefs=PrefsManager.getInstance(host);
        boolean small="A5".equals(prefs.getPdfPaperSize());
        width=small?420:595;
        height=small?595:842;
        rtl=host.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        shop=prefs.getString(PrefsManager.KEY_SHOP_NAME_AR,"");
        time=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(date);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    static File write(Activity host,List<CountLine> rows,Date date,String user,String filter,Map<CountLine,List<String>> dates) throws IOException {
        PdfDocument doc=new PdfDocument();
        try {
            new StockCountPdf(host,date,user,filter,dates).render(doc,rows);
            File file=File.createTempFile("StockCount-", ".pdf",host.getCacheDir());
            try(var stream=new FileOutputStream(file)){ doc.writeTo(stream); }
            return file;
        } finally { doc.close(); }
    }

    private void text(String value,float x,float baseline,float space,float size,int color){
        paint.setColor(color);
        paint.setTextSize(size);
        float span=paint.measureText(value);
        if(span>space) paint.setTextSize(size*space/span);
        canvas.drawText(value,x,baseline,paint);
    }

    private void line(CountLine row){
        boolean header=row==null;
        int h=header?23:46;
        int[] portions={40,12,16,16,16};
        String[] values=header?new String[]{host.getString(R.string.count80_item),host.getString(R.string.count80_unit),
                host.getString(R.string.count80_qty),host.getString(R.string.count80_actual),host.getString(R.string.count80_diff)}
                :new String[]{safe(row.name),safe(row.unit),quantity(row),"",""};
        float edge=rtl?width-18:18;
        for(int i=0;i<values.length;i++){
            float size=(width-36)*portions[i]/100f;
            float left=rtl?edge-size:edge;
            paint.setColor(header?GREEN:0xffc6d5d1);
            paint.setStyle(header?Paint.Style.FILL:Paint.Style.STROKE);
            canvas.drawRect(left,y,left+size,y+h,paint);
            paint.setStyle(Paint.Style.FILL);
            float center=left+size/2;
            boolean item=!header && i==0;
            text(values[i],center,y+(item?14:h/2+4),size-5,width==420?10:12,header?Color.WHITE:Color.BLACK);
            if(item){
                text(safe(row.barcode),center,y+27,size-5,9,Color.DKGRAY);
                List<String> days=dates.get(row);
                String first=days.get(0);
                String label=first.isEmpty()?host.getString(R.string.unknown134):
                        host.getString(R.string.expiry_date)+" · "+first;
                if(days.size()>1)label+="  (+"+(days.size()-1)+")";
                text(label,center,y+40,size-5,9,GREEN);
            }
            edge+=rtl?-size:size;
        }
        y+=h;
    }

    private void render(PdfDocument doc,List<CountLine> rows){
        int index=0,page=0;
        while(index<rows.size()){
            var sheet=doc.startPage(new PdfDocument.PageInfo.Builder(width,height,++page).create());
            try {
                canvas=sheet.getCanvas();
                text(shop+" • "+host.getString(R.string.count80_title),width/2,28,width-40,16,GREEN);
                text(time+"   |   "+page,width/2,45,width-40,10,Color.DKGRAY);
                text(host.getString(R.string.expiry_date)+" · "+filter,width/2,60,width-40,10,GREEN);
                text(host.getString(R.string.stock_hint134),width/2,74,width-40,9,Color.DKGRAY);
                y=80;
                while(index<rows.size() && y+94<=height-42){
                    CountLine first=rows.get(index);
                    text(first.storeName+"   /   "+group(host,first.groupName),width/2,y+16,width-40,12,GREEN);
                    y+=25;
                    line(null);
                    do {
                        line(rows.get(index++));
                        if(index==rows.size()) break;
                        CountLine next=rows.get(index);
                        if(!next.storeId.equals(first.storeId) || !next.groupName.equals(first.groupName)) break;
                    } while(y+46<=height-42);
                }
                text("Safi Pro   •   "+user+"      |      "+host.getString(R.string.count80_sign)+"  ____________",
                        width/2,height-18,width-40,10,GREEN);
            } finally { doc.finishPage(sheet); }
        }
    }
}
