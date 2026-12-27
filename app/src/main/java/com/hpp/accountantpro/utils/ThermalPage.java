package com.hpp.accountantpro.utils;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.View;
import java.util.ArrayList;
import androidx.recyclerview.widget.*;

final class ThermalPage {
    final int width;
    private final boolean rtl;
    private final ArrayList<Row> rows=new ArrayList<>();
    private final Paint rule=new Paint();

    ThermalPage(Context c,int cols) {
        width=cols==32?384:576;
        rtl=c.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        rule.setColor(Color.BLACK);
        rule.setStrokeWidth(2);
    }

    void text(StringBuilder text) {
        for (String line:text.toString().split("\n")) {
            if (line.trim().isEmpty()) continue;
            if (line.trim().matches("[-_=ـ]{3,}")) {
                if (rows.isEmpty() || rows.get(rows.size()-1).cells.length!=0) rows.add(new Row(false));
            } else rows.add(new Row(false,line));
        }
        text.setLength(0);
    }

    void table(boolean heading,String... values) { rows.add(new Row(heading,values)); }

    private final class Row {
        final StaticLayout[] cells;
        final int[] left;
        int height=14;
        Row(boolean heading,String... values) {
            cells=new StaticLayout[values.length];
            left=new int[cells.length];
            int[] edge={0,34,53,76,100};
            for (int i=0;i<cells.length;i++) {
                int start=cells.length==1?0:(width-16)*edge[i]/100;
                int end=cells.length==1?width-16:(width-16)*edge[i+1]/100;
                left[i]=ThermalMath.columnStart(width,start,end,rtl);
                int space=end-start-8;
                TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
                p.setTypeface(Typeface.create("sans-serif-medium",heading?Typeface.BOLD:Typeface.NORMAL));
                p.setTextSize(cells.length==1?24:width==384?18:22);
                String value=values[i];
                if (i>=2 && !heading && p.measureText(value)>space)
                    p.setTextSize(Math.max(12,p.getTextSize()*space/p.measureText(value)));
                cells[i]=StaticLayout.Builder.obtain(value,0,value.length(),p,space)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setTextDirection(rtl?TextDirectionHeuristics.FIRSTSTRONG_RTL:TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setIncludePad(true).build();
                height=Math.max(height,cells[i].getHeight()+6);
            }
        }

        void draw(Canvas canvas) {
            if (cells.length==0) {
                for (int x=8;x<width-8;x+=16) canvas.drawLine(x,7,Math.min(width-8,x+10),7,rule);
                return;
            }
            for (int i=0;i<cells.length;i++) {
                if (cells.length>1) canvas.drawLine(left[i],0,left[i],height,rule);
                canvas.save();
                canvas.translate(left[i]+4,(height-cells[i].getHeight())/2);
                cells[i].draw(canvas);
                canvas.restore();
            }
            if (cells.length>1) {
                canvas.drawLine(width-8,0,width-8,height,rule);
                canvas.drawLine(8,1,width-8,1,rule);
                canvas.drawLine(8,height-1,width-8,height-1,rule);
            }
        }
    }

    void write(java.io.ByteArrayOutputStream out) throws java.io.IOException {
        for (Row row:rows) for (int y=0;y<row.height;y+=128) {
            Bitmap strip=Bitmap.createBitmap(width,Math.min(128,row.height-y),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(strip);
            canvas.drawColor(Color.WHITE);
            canvas.translate(0,-y);
            row.draw(canvas);
            out.write(ThermalPrinterManager.encodeBitmapEscPosRaster(strip));
            strip.recycle();
        }
    }

    private final class Proof extends View {
        Row row;
        Proof(Context c) { super(c); }
        @Override protected void onMeasure(int w,int h) {
            int pixels=MeasureSpec.getSize(w);
            setMeasuredDimension(pixels,Math.round(row.height*pixels/(float)width));
        }
        @Override protected void onDraw(Canvas c) {
            float scale=getWidth()/(float)width;
            c.scale(scale,scale);
            row.draw(c);
        }
    }
    void preview(RecyclerView list) {
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return rows.size(); }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup parent,int type) {
                return new RecyclerView.ViewHolder(new Proof(parent.getContext())) {};
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h,int position) {
                Proof proof=(Proof)h.itemView;
                proof.row=rows.get(position);
                proof.requestLayout();
                proof.invalidate();
            }
        });
    }
}
