package com.hpp.accountantpro.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.pdf.PdfDocument;
import android.os.Environment;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.JournalEntryLine;
import com.hpp.accountantpro.data.entities.StockMovement;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveDateRangeHelper;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ChartSeries;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.FinancialReportPayload;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.KpiItem;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportGroup;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportLineItem;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementEntry;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementFilter;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.google.zxing.qrcode.QRCodeWriter;

/**
 * الكلاس المشترك لتصميم تقارير PDF التنفيذية (هيدر + فوتر + بطاقات + جداول + QR + ختم + تفقيط + رسم بياني).
 * لا يمس الفواتير/المرتجعات/السندات. يرث الخطوط من AppFontHelper والاتجاه من اللغة النشطة.
 */
public final class PdfReportDesign {

    private PdfReportDesign() {}

    private static final int NORMAL = 0, GROUP = 1, SUBTOTAL = 2, GRAND = 3, MID = 4;

    private static class Col { String title; float w; int align; Col(String t, float w, int a){title=t;this.w=w;align=a;} }
    private static class Row { int type; String[] v; String[] sub; Row(int t, String[] v, String[] sub){type=t;this.v=v;this.sub=sub;} }

    private static boolean rtl(Context c){ return TextUtils.getLayoutDirectionFromLocale(c.getResources().getConfiguration().getLocales().get(0)) == View.LAYOUT_DIRECTION_RTL; }
    private static int identity(Context c){
        String hex = PrefsManager.getInstance(c).getString(PrefsManager.KEY_PDF_IDENTITY_COLOR, "#006C50");
        try { return Color.parseColor(hex); } catch (Exception e){ return Color.parseColor("#006C50"); }
    }
    private static TextPaint tp(Context c, boolean bold, float size, int color){
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(AppFontHelper.getAppTypeface(c, bold));
        p.setTextSize(size); p.setColor(color); return p;
    }
    private static StaticLayout sl(CharSequence txt, TextPaint p, int width, Layout.Alignment align){
        return StaticLayout.Builder.obtain(txt, 0, txt.length(), p, Math.max(10, width))
                .setAlignment(align).setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
    }
    private static Layout.Alignment alignFor(int a, boolean rtl){
        if (a == 1) return Layout.Alignment.ALIGN_CENTER;
        if (a == 2) return Layout.Alignment.ALIGN_OPPOSITE;
        return Layout.Alignment.ALIGN_NORMAL;
    }
    private static int mix(int color, float alpha){ return Color.argb((int)(255*alpha), Color.red(color), Color.green(color), Color.blue(color)); }
    private static int blend(int color, float alpha){
        int r=(int)(255+(Color.red(color)-255)*alpha), g=(int)(255+(Color.green(color)-255)*alpha), b=(int)(255+(Color.blue(color)-255)*alpha);
        return Color.rgb(r,g,b);
    }
    private static String f(double v){ return ExecutiveReportModels.formatAmount(v); }
    private static String fc(double v, String cur){ return ExecutiveReportModels.formatCurrency(v, cur); }
    private static String pct(double v, double base){ return base > 0.005 ? String.format(Locale.US, "%.1f%%", Math.abs(v)/base*100.0) : "0%"; }
    private static String dmy(long ts){ return new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(new Date(ts)); }

    // ============================ PUBLIC RENDERERS ============================
    public static File renderFinancial(Context c, FinancialReportPayload p, long from, long to, PdfReportManager.PaperSize size){
        c = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(c);
        List<Col> cols = new ArrayList<>(); List<Row> rows = new ArrayList<>();
        List<KpiItem> kpis = new ArrayList<>(); KpiItem highlight = null;
        boolean showPercent = !p.operational && p.reportType == ExecutiveReportModels.ReportType.INCOME_STATEMENT;
        String cur = p.currencySymbol;
        if (p.reportType == ExecutiveReportModels.ReportType.STOCK_LOW) {
            cols.add(new Col(p.exportHeaders[0],.50f,1));
            cols.add(new Col(p.exportHeaders[1],.25f,1));
            cols.add(new Col(p.exportHeaders[2],.25f,1));
            java.text.DecimalFormat qty = new java.text.DecimalFormat("#,##0.####", java.text.DecimalFormatSymbols.getInstance(Locale.US));
            for (ReportsDao.ReportRow row : p.exportRows)
                rows.add(new Row(NORMAL,new String[]{row.name,qty.format(row.count),qty.format(row.total)},null));
            rows.add(new Row(GRAND,new String[]{p.finalTotalLabel,qty.format(p.finalTotalAmount),""},null));
            kpis.add(p.kpi1); kpis.add(p.kpi2); kpis.add(p.kpi3); kpis.add(p.kpi4); highlight=p.kpi1;
        } else if (p.reportType == ExecutiveReportModels.ReportType.TRIAL_BALANCE){
            cols.add(new Col(c.getString(R.string.pdf2_col_code), .13f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_account), .35f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_move_dr), .13f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_move_cr), .13f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_bal_dr), .13f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_bal_cr), .13f, 1));
            double sDr=0,sCr=0,sBd=0,sBc=0;
            for (ReportsDao.ReportRow r : p.exportRows){
                String code=r.name, acc=r.name; int i=r.name.indexOf(" - ");
                if (i>0){ code=r.name.substring(0,i); acc=r.name.substring(i+3); }
                double bd=Math.max(r.count-r.total,0), bc=Math.max(r.total-r.count,0);
                sDr+=r.count; sCr+=r.total; sBd+=bd; sBc+=bc;
                rows.add(new Row(NORMAL, new String[]{code,acc,f(r.count),f(r.total),f(bd),f(bc)}, null));
            }
            rows.add(new Row(GRAND, new String[]{"",c.getString(R.string.pdf2_grand_total),f(sDr),f(sCr),f(sBd),f(sBc)}, null));
            kpis.add(p.kpi1); kpis.add(p.kpi2); kpis.add(p.kpi3); kpis.add(p.kpi4); highlight=p.kpi1;
        } else if (p.reportType == ExecutiveReportModels.ReportType.BALANCE_SHEET){
            cols.add(new Col(c.getString(R.string.pdf2_col_account), .72f, 1));
            cols.add(new Col(c.getString(R.string.pdf2_col_amount_cur, cur), .28f, 1));
            double assets=0, liabEq=0;
            for (int g=0; g<p.groups.size(); g++){
                ReportGroup gr=p.groups.get(g);
                rows.add(new Row(GROUP, new String[]{gr.title,""}, null));
                for (ReportLineItem it : gr.items) rows.add(new Row(NORMAL, new String[]{it.label, fc(it.amount,cur)}, null));
                rows.add(new Row(SUBTOTAL, new String[]{gr.totalLabel, fc(gr.totalAmount,cur)}, null));
                if (g==0) assets=gr.totalAmount; else liabEq+=gr.totalAmount;
            }
            rows.add(new Row(GRAND, new String[]{c.getString(R.string.pdf2_grand_liab_eq), fc(liabEq,cur)}, null));
            rows.add(new Row(GRAND, new String[]{c.getString(R.string.pdf2_grand_assets), fc(assets,cur)}, null));
            kpis.add(p.kpi1); kpis.add(p.kpi2); kpis.add(p.kpi3); kpis.add(p.kpi4); highlight=p.kpi1;
        } else {
            if (showPercent){
                cols.add(new Col(c.getString(R.string.pdf2_col_desc), .60f, 1));
                cols.add(new Col(c.getString(R.string.pdf2_col_percent), .16f, 1));
                cols.add(new Col(c.getString(R.string.pdf2_col_amount_cur, cur), .24f, 1));
            } else {
                cols.add(new Col(c.getString(R.string.pdf2_col_desc), .70f, 1));
                cols.add(new Col(p.countsOnly ? p.exportHeaders[1] : c.getString(R.string.pdf2_col_amount_cur, cur), .30f, 1));
            }
            double base = (!p.groups.isEmpty()) ? Math.abs(p.groups.get(0).totalAmount) : 0;
            for (ReportGroup gr : p.groups){
                rows.add(new Row(GROUP, new String[]{gr.title, showPercent?"":"", showPercent?"":""}, null));
                for (ReportLineItem it : gr.items){
                    String pc = showPercent ? pct(it.amount, base) : "";
                    rows.add(new Row(NORMAL, showPercent? new String[]{it.label,pc,f(it.amount)} : new String[]{p.operational && it.subtitle!=null ? it.label+" · "+it.subtitle : it.label, f(it.amount)}, null));
                }
                rows.add(new Row(SUBTOTAL, showPercent? new String[]{gr.totalLabel, pct(gr.totalAmount,base), fc(gr.totalAmount,cur)} : new String[]{gr.totalLabel, fc(gr.totalAmount,cur)}, null));
                if (gr.highlightBannerLabel != null && gr.highlightBannerAmount != null){
                    rows.add(new Row(MID, showPercent? new String[]{gr.highlightBannerLabel, pct(gr.highlightBannerAmount,base), fc(gr.highlightBannerAmount,cur)} : new String[]{gr.highlightBannerLabel, fc(gr.highlightBannerAmount,cur)}, null));
                }
            }
            rows.add(new Row(GRAND, showPercent? new String[]{p.finalTotalLabel, pct(p.finalTotalAmount,base), fc(p.finalTotalAmount,cur)} : new String[]{p.finalTotalLabel, fc(p.finalTotalAmount,cur)}, null));
            if (p.reportType == ExecutiveReportModels.ReportType.INCOME_STATEMENT){ kpis.add(p.kpi2); kpis.add(p.kpi3); kpis.add(p.kpi4); kpis.add(p.kpi1); highlight=p.kpi1; }
            else { kpis.add(p.kpi1); kpis.add(p.kpi2); kpis.add(p.kpi3); kpis.add(p.kpi4); highlight=p.kpi1; }
        }
        boolean chart = !p.operational && size == PdfReportManager.PaperSize.A4 && (
                p.reportType == ExecutiveReportModels.ReportType.INCOME_STATEMENT
                || p.reportType == ExecutiveReportModels.ReportType.CASHFLOW_IN_OUT
                || p.reportType == ExecutiveReportModels.ReportType.PROFIT_ZAKAT_TAX);
        String period = p.isAsOfDateReport ? c.getString(R.string.exec_rep_subtitle_as_of, new SimpleDateFormat("dd/MM/yyyy",Locale.US).format(new Date(to)), cur)
                : ExecutiveDateRangeHelper.formatRange(from,to);
        String words = p.showAmountInWords ? c.getString(R.string.pdf2_words_amount) + " " + Tafqeet.toWords(c, Math.abs(p.amountInWordsValue)) : null;
        String qr = c.getString(R.string.pdf2_system_name) + "\n" + p.title + "\n" + period + "\n" + p.finalTotalLabel + ": " + fc(p.finalTotalAmount, cur);
        return build(c, size, p.title, period, cur, kpis, highlight, null, cols, rows, chart? p : null, words, qr, cols.size()<=3);
    }

    public static File renderStatement(Context c, StatementPayload p, long from, long to, PdfReportManager.PaperSize size){
        c = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(c);
        String cur = p.currencySymbol;
        List<Col> cols = new ArrayList<>();
        cols.add(new Col(c.getString(R.string.exec_rep_col_date_doc), .18f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_desc), .44f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_debit), .12f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_credit), .12f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_balance), .14f, 1));
        List<Row> rows = new ArrayList<>();
        for (StatementEntry e : p.entries){
            boolean open = e.type == StatementFilter.OPENING;
            String dr = open ? "0" : (e.debit > 0.005 ? f(e.debit) : "-");
            String cr = open ? "0" : (e.credit > 0.005 ? f(e.credit) : "-");
            String tag = "[" + tagLabel(c, e.type) + "]";
            rows.add(new Row(NORMAL, new String[]{e.dateText, e.description, dr, cr, f(e.runningBalance)},
                    new String[]{e.docNumber, tag, null, null, null}));
        }
        String summary = c.getString(R.string.exec_rep_stmt_footer_summary, f(p.totalDebit), f(p.totalCredit), fc(p.currentBalance, cur));
        rows.add(new Row(GRAND, new String[]{c.getString(R.string.pdf2_total_movements), summary, f(p.totalDebit), f(p.totalCredit), fc(p.currentBalance, cur)}, null));
        List<KpiItem> kpis = new ArrayList<>();
        KpiItem curKpi = new KpiItem(c.getString(R.string.exec_rep_stmt_current_balance), fc(p.currentBalance, cur),
                c.getString(p.isDebitBalance ? R.string.exec_rep_stmt_debit_badge : R.string.exec_rep_stmt_credit_badge), p.isDebitBalance, false, false);
        kpis.add(curKpi);
        kpis.add(new KpiItem(c.getString(R.string.exec_rep_stmt_opening_bal), fc(p.openingBalance, cur), null));
        kpis.add(new KpiItem(c.getString(R.string.exec_rep_stmt_total_debit), fc(p.totalDebit, cur), null).withSub(c.getString(R.string.exec_rep_stmt_tx_unit, p.entries.size())));
        kpis.add(new KpiItem(c.getString(R.string.exec_rep_stmt_total_credit), fc(p.totalCredit, cur), null));
        String info = c.getString(R.string.pdf2_info_account, p.accountName) + "    " + c.getString(R.string.pdf2_info_code, p.accountCode)
                + (p.accountPhone != null && !p.accountPhone.trim().isEmpty() && !"-".equals(p.accountPhone) ? "    " + c.getString(R.string.pdf2_info_phone, p.accountPhone) : "");
        String period = ExecutiveDateRangeHelper.formatRange(from, to);
        String words = c.getString(R.string.pdf2_words_balance) + " " + Tafqeet.toWords(c, Math.abs(p.currentBalance));
        String qr = c.getString(R.string.pdf2_system_name) + "\n" + p.accountName + "\n" + c.getString(R.string.exec_rep_title_statement) + "\n" + period + "\n"
                + c.getString(R.string.exec_rep_stmt_total_debit) + ": " + f(p.totalDebit) + " | " + c.getString(R.string.exec_rep_stmt_total_credit) + ": " + f(p.totalCredit);
        return build(c, size, c.getString(R.string.exec_rep_title_statement), period, cur, kpis, curKpi, info, cols, rows, null, words, qr, false);
    }

    public static File renderStockCard(Context c, String name, String unit, List<StockMovement> moves,
                                       double opening, long from, long to, PdfReportManager.PaperSize size){
        c = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(c);
        List<Col> cols=new ArrayList<>(); List<Row> rows=new ArrayList<>();
        cols.add(new Col(c.getString(R.string.exec_rep_col_date_doc), .18f, 1));
        cols.add(new Col(c.getString(R.string.description), .34f, 1));
        cols.add(new Col(c.getString(R.string.sc_col_in), .16f, 1));
        cols.add(new Col(c.getString(R.string.sc_col_out), .16f, 1));
        cols.add(new Col(c.getString(R.string.sc_col_balance), .16f, 1));
        double running=opening, tIn=0, tOut=0;
        if (Math.abs(opening)>0.0005) rows.add(new Row(NORMAL, new String[]{c.getString(R.string.sc_opening_bf),"-","-",f(opening)}, null));
        if (moves!=null) for (StockMovement mv: moves){
            tIn+=mv.quantityIn; tOut+=mv.quantityOut; running+=mv.quantityIn-mv.quantityOut;
            String lbl=moveLabel(c,mv.movementType);
            String sub=(mv.notes!=null && !mv.notes.trim().isEmpty() && !mv.notes.trim().equals(lbl))? mv.notes.trim():null;
            rows.add(new Row(NORMAL, new String[]{dmy(mv.movementDate), lbl,
                    mv.quantityIn>0.0005? f(mv.quantityIn):"-", mv.quantityOut>0.0005? f(mv.quantityOut):"-", f(running)},
                    new String[]{null, sub, null, null}));
        }
        rows.add(new Row(GRAND, new String[]{c.getString(R.string.pdf2_total_movements), f(tIn), f(tOut), f(running)}, null));
        List<KpiItem> kpis=new ArrayList<>();
        KpiItem cur=new KpiItem(c.getString(R.string.sc_col_balance), f(running)+(unit!=null&&!unit.isEmpty()? " "+unit:""), null);
        kpis.add(cur);
        kpis.add(new KpiItem(c.getString(R.string.sc_kpi_in), f(tIn), null));
        kpis.add(new KpiItem(c.getString(R.string.sc_kpi_out), f(tOut), null));
        kpis.add(new KpiItem(c.getString(R.string.sc_kpi_items), String.valueOf(moves!=null?moves.size():0), null));
        String title=(name!=null?name:"")+" - "+c.getString(R.string.fr_report_sc_title);
        String period=ExecutiveDateRangeHelper.formatRange(from,to);
        String qr=c.getString(R.string.pdf2_system_name)+"\n"+title+"\n"+period+"\n"+c.getString(R.string.sc_col_balance)+": "+f(running);
        return build(c,size,title,period,com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.resolveCurrencySymbol(c),kpis,cur,null,cols,rows,null,null,qr,false);
    }

    public static File renderJournal(Context c, List<JournalEntry> entries, Map<String,List<JournalEntryLine>> lines,
                                     Map<String,String> accLabels, long from, long to, PdfReportManager.PaperSize size){
        c = com.hpp.accountantpro.ui.base.BasicActivity.wrapContextWithLanguage(c);
        List<Col> cols=new ArrayList<>(); List<Row> rows=new ArrayList<>();
        cols.add(new Col(c.getString(R.string.exec_rep_col_date_doc), .28f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_desc), .42f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_debit), .15f, 1));
        cols.add(new Col(c.getString(R.string.exec_rep_col_credit), .15f, 1));
        double sDr=0,sCr=0; int rev=0;
        if (entries != null) for (JournalEntry e : entries) {
            sDr += e.totalDebit;
            sCr += e.totalCredit;
            if ("REVERSED".equals(e.status)) rev++;
            String desc = (e.description != null && !e.description.trim().isEmpty())
                    ? e.description.trim()
                    : (e.referenceType != null ? e.referenceType : "-");
            String tag = journalTypeLabel(c, e.referenceType);
            StringBuilder fxNote = new StringBuilder();
            List<JournalEntryLine> jeLines = (lines != null && e.id != null) ? lines.get(e.id) : null;
            if (jeLines != null) {
                for (JournalEntryLine l : jeLines) {
                    if (l != null && l.foreignAmount > 0.005 && Math.abs(l.exchangeRate - 1.0) > 0.0001) {
                        if (fxNote.length() > 0) fxNote.append(" | ");
                        fxNote.append(f(l.foreignAmount)).append(" @ ").append(f(l.exchangeRate));
                    }
                }
            }
            String subDesc = (fxNote.length() > 0)
                    ? (tag + " · " + c.getString(R.string.pdf2_jrn_fx_prefix) + " " + fxNote)
                    : tag;
            rows.add(new Row(NORMAL,
                    new String[] { e.entryNumber != null ? e.entryNumber : "-", desc, f(e.totalDebit), f(e.totalCredit) },
                    new String[] { dmy(e.entryDate), subDesc, null, null }));
        }
        rows.add(new Row(GRAND, new String[]{c.getString(R.string.exec_rep_total_line), "", f(sDr), f(sCr)}, null));
        List<KpiItem> kpis=new ArrayList<>();
        KpiItem dr=new KpiItem(c.getString(R.string.exec_rep_kpi_total_debit), f(sDr), null);
        kpis.add(dr);
        kpis.add(new KpiItem(c.getString(R.string.exec_rep_kpi_total_credit), f(sCr), null));
        kpis.add(new KpiItem(c.getString(R.string.exec_rep_kpi_records_count), String.valueOf(entries!=null?entries.size():0), null));
        kpis.add(new KpiItem(c.getString(R.string.exec_jrn_kpi_reversed), String.valueOf(rev), null));
        String title=c.getString(R.string.report_journal_entries_title);
        String period=ExecutiveDateRangeHelper.formatRange(from,to);
        String qr=c.getString(R.string.pdf2_system_name)+"\n"+title+"\n"+period+"\n"+c.getString(R.string.exec_rep_kpi_total_debit)+": "+f(sDr);
        return build(c,size,title,period,com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.resolveCurrencySymbol(c),kpis,dr,null,cols,rows,null,null,qr,false);
    }

    private static String journalTypeLabel(Context c, String t){
        if (t==null) t="";
        if ("SALES".equals(t)) return c.getString(R.string.exec_jrn_tag_sales);
        if ("PURCHASE".equals(t)) return c.getString(R.string.exec_jrn_tag_purchase);
        if ("SALES_RETURN".equals(t)) return c.getString(R.string.exec_jrn_tag_sales_return);
        if ("PURCHASE_RETURN".equals(t)) return c.getString(R.string.exec_jrn_tag_purchase_return);
        if ("COGS".equals(t)||"COGS_RETURN".equals(t)) return c.getString(R.string.exec_jrn_tag_cogs);
        if ("RECEIPT".equals(t)) return c.getString(R.string.exec_jrn_tag_receipt);
        if ("PAYMENT".equals(t)||"EXPENSE".equals(t)) return c.getString(R.string.exec_jrn_tag_payment);
        if ("OPENING".equals(t)||"OPENING_STOCK".equals(t)) return c.getString(R.string.exec_jrn_tag_opening);
        if ("REVERSAL".equals(t)) return c.getString(R.string.exec_jrn_tag_reversal);
        if ("TRANSFER".equals(t)||"BOX_TRANSFER".equals(t)) return c.getString(R.string.exec_jrn_tag_transfer);
        if ("ADJUSTMENT".equals(t)||"STOCK_AUDIT".equals(t)) return c.getString(R.string.exec_jrn_tag_adjustment);
        return c.getString(R.string.exec_jrn_tag_manual);
    }
    private static String moveLabel(Context c, String t){
        if (t==null) t="";
        if ("OPENING".equals(t)) return c.getString(R.string.stock_move_opening);
        if ("SALE".equals(t)) return c.getString(R.string.sc_move_sale);
        if ("PURCHASE".equals(t)) return c.getString(R.string.sc_move_purchase);
        if ("SALES_RETURN".equals(t)) return c.getString(R.string.sc_move_sales_return);
        if ("PURCHASE_RETURN".equals(t)) return c.getString(R.string.sc_move_purchase_return);
        if ("ADJUSTMENT_IN".equals(t)) return c.getString(R.string.sc_move_adjust_in);
        if ("ADJUSTMENT_OUT".equals(t)) return c.getString(R.string.sc_move_adjust_out);
        if ("TRANSFER_IN".equals(t)) return c.getString(R.string.sc_move_transfer_in);
        if ("TRANSFER_OUT".equals(t)) return c.getString(R.string.sc_move_transfer_out);
        return c.getString(R.string.sc_move_other);
    }
    private static String tagLabel(Context c, StatementFilter t){
        switch (t){
            case INVOICE: return c.getString(R.string.exec_rep_tag_invoice);
            case RECEIPT: return c.getString(R.string.exec_rep_tag_receipt);
            case PAYMENT: return c.getString(R.string.exec_rep_tag_payment);
            case OPENING: return c.getString(R.string.exec_rep_tag_opening);
            default: return c.getString(R.string.exec_rep_tag_journal);
        }
    }

    // ============================ SHARED BUILD ============================
    private static File build(Context c, PdfReportManager.PaperSize size, String title, String period, String cur,
                              List<KpiItem> kpis, KpiItem highlight, String infoBar,
                              List<Col> cols, List<Row> rows, FinancialReportPayload chartPayload,
                              String words, String qrText, boolean indent){
        int W=size.width, H=size.height, M=size.margin; float S=size.scale;
        int id = identity(c); boolean rtl = rtl(c);
        int usable = W - 2*M;
        float headerH = 106*S, titleH = 46*S, kpiH = 64*S, infoH = (infoBar!=null? 26*S:0), chartH = (chartPayload!=null? 130*S:0);
        float firstExtra = headerH + titleH + kpiH + infoH + chartH + 10*S;
        float tailH = (words!=null? 26*S:0) + 60*S + 12*S;
        float footerH = 30*S;
        float hdrH = 22*S, padV = 5*S;
        float avail = H - 2*M - footerH;

        TextPaint cellP = tp(c, false, 9.2f*S, Color.parseColor("#111827"));
        float[] colW = new float[cols.size()]; float[] colX = new float[cols.size()];
        float cursor = rtl ? (W-M) : M;
        for (int i=0;i<cols.size();i++){ colW[i]=usable*cols.get(i).w; if (rtl){ colX[i]=cursor-colW[i]; cursor-=colW[i]; } else { colX[i]=cursor; cursor+=colW[i]; } }

        float[] rh = new float[rows.size()];
        for (int r=0;r<rows.size();r++){
            Row row=rows.get(r);
            if (row.type==GROUP){ rh[r]=20*S; continue; }
            if (row.type==GRAND||row.type==MID){ rh[r]=24*S; continue; }
            if (row.type==SUBTOTAL){ rh[r]=22*S; continue; }
            float max=0;
            for (int i=0;i<cols.size();i++){
                float mw=colW[i]; if (indent && i==0) mw-=42.5f*S;
                StaticLayout l = sl(cellText(row,i), cellP, (int)(mw-8*S), alignFor(cols.get(i).align,rtl));
                max=Math.max(max,l.getHeight());
            }
            rh[r]=max+2*padV;
        }
        List<Integer> breaks = new ArrayList<>(); breaks.add(0);
        float y = firstExtra + hdrH; int pageIdx=0;
        for (int r=0;r<rows.size();r++){
            float need = rh[r];
            boolean lastRow = (r==rows.size()-1);
            float reserve = lastRow ? tailH : 0;
            float limit = (pageIdx==0? (M+avail) : (M+avail)) - reserve;
            if (y + need > limit && r>breaks.get(breaks.size()-1)){ breaks.add(r); pageIdx++; y = M + hdrH; }
            y += need;
        }
        int pageCount = breaks.size();

        PdfDocument doc = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int pg=0; pg<pageCount; pg++){
            PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W,H,pg+1).create());
            Canvas cv = page.getCanvas();
            cv.drawColor(Color.WHITE);
            float yy = M;
            if (pg==0){
                yy = drawHeader(c,cv,paint,W,M,S,id,rtl,title,period,cur);
                yy = drawKpis(c,cv,W,M,S,id,rtl,kpis,highlight,yy);
                if (infoBar!=null) yy = drawInfoBar(c,cv,W,M,S,infoBar,yy);
                if (chartPayload!=null) yy = drawChart(c,cv,W,M,S,id,chartPayload,yy);
                yy += 6*S;
            }
            yy = drawTableHeader(c,cv,paint,W,M,S,id,rtl,cols,colX,colW,hdrH,yy,indent);
            int start=breaks.get(pg), end=(pg+1<pageCount? breaks.get(pg+1): rows.size());
            for (int r=start;r<end;r++) yy = drawRow(c,cv,paint,W,M,S,id,rtl,cols,colX,colW,rows.get(r),rh[r],padV,r,yy,cellP,indent);
            if (pg==pageCount-1){
                yy += 8*S;
                if (words!=null) yy = drawWords(c,cv,W,M,S,words,yy);
                yy = drawSignature(c,cv,W,M,S,id,rtl,yy);
                drawQr(c,cv,W,M,S,qrText,yy);
            }
            drawFooter(c,cv,W,H,M,S,id,rtl,pg+1,pageCount);
            doc.finishPage(page);
        }
        return save(c,doc,title);
    }

    private static String cellText(Row row,int i){
        String a = i<row.v.length? row.v[i] : "";
        String b = (row.sub!=null && i<row.sub.length)? row.sub[i] : null;
        if (b!=null && !b.trim().isEmpty()) return a+"\n"+b;
        return a==null?"":a;
    }

    private static float drawHeader(Context c, Canvas cv, Paint p, int W, int M, float S, int id, boolean rtl, String title, String period, String cur){
        PrefsManager prefs = PrefsManager.getInstance(c);
        boolean showHeader=prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER,true);
        boolean showName=prefs.getBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME,true);
        boolean showAddress=prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS,true);
        boolean showPhone=prefs.getBoolean(PrefsManager.KEY_PRINT_PHONE,true);
        boolean showTax=prefs.getBoolean(PrefsManager.KEY_PRINT_TAX_NUMBER,true);
        boolean showCr=prefs.getBoolean(PrefsManager.KEY_PRINT_CR_NUMBER,false);
        boolean showDate=prefs.getBoolean(PrefsManager.KEY_PRINT_DATE,true);
        boolean showTime=prefs.getBoolean(PrefsManager.KEY_PRINT_TIME,true);
        String address=prefs.getString(PrefsManager.KEY_ADDRESS,""), phone=prefs.getString(PrefsManager.KEY_MOBILE,"");
        float y=M;
        String logo = prefs.getBoolean(PrefsManager.KEY_PRINT_LOGO,true)? prefs.getString(PrefsManager.KEY_LOGO_PATH,"") : "";
        float logoSize=44*S; boolean hasLogo=false;
        if (!logo.isEmpty()){ Bitmap b=BitmapFactory.decodeFile(logo); if (b!=null){ Bitmap sc=Bitmap.createScaledBitmap(b,(int)logoSize,(int)logoSize,true); float lx=rtl? (W-M-logoSize):M; cv.drawBitmap(sc,lx,y,p); hasLogo=true; } }
        float tx = hasLogo? (rtl? (W-M-logoSize-8*S):(M+logoSize+8*S)) : (rtl? (W-M):M);
        p.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
        p.setTypeface(AppFontHelper.getAppTypeface(c,true)); p.setColor(Color.parseColor("#111827")); p.setTextSize(15*S);
        String name = rtl? prefs.getString(PrefsManager.KEY_SHOP_NAME_AR,"") : prefs.getString(PrefsManager.KEY_SHOP_NAME_EN,"");
        if (name.trim().isEmpty()) name = rtl? prefs.getString(PrefsManager.KEY_SHOP_NAME_EN,"") : prefs.getString(PrefsManager.KEY_SHOP_NAME_AR,"");
        if (name.trim().isEmpty()) name = c.getString(R.string.app_name);
        if (showHeader && showName) cv.drawText(name, tx, y+15*S, p);
        p.setTypeface(AppFontHelper.getAppTypeface(c,false)); p.setColor(Color.parseColor("#6B7280")); p.setTextSize(9*S);
        if (showHeader) cv.drawText(c.getString(R.string.pdf2_system_subtitle), tx, y+29*S, p);
        y += 40*S;
        p.setTextSize(8.6f*S); p.setColor(Color.parseColor("#374151"));
        String tax=prefs.getString(PrefsManager.KEY_TAX_NUMBER,""), cr=prefs.getString(PrefsManager.KEY_CR_NUMBER,"");
        String printed=new SimpleDateFormat(showTime? "dd/MM/yyyy HH:mm":"dd/MM/yyyy",Locale.US).format(new Date());
        float startX = rtl? (W-M):M; float midX=W/2f; float endX=rtl? M:(W-M);
        p.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
        if (showCr && !cr.trim().isEmpty()) cv.drawText(c.getString(R.string.pdf2_meta_cr, cr), startX, y+10*S, p);
        p.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT);
        if (showDate) cv.drawText(c.getString(R.string.pdf2_meta_printed, printed), endX, y+10*S, p);
        p.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
        if (showTax && !tax.trim().isEmpty()) cv.drawText(c.getString(R.string.pdf2_meta_tax, tax), startX, y+24*S, p);
        p.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT);
        if (cur!=null && !cur.isEmpty()) cv.drawText(c.getString(R.string.pdf2_meta_currency, cur), endX, y+24*S, p);
        boolean hasAddr = showAddress && !address.trim().isEmpty();
        boolean hasPhone = showPhone && !phone.trim().isEmpty();
        float extraRow = (hasAddr||hasPhone)? 14*S : 0;
        if (extraRow>0){
            p.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
            if (hasAddr) cv.drawText(address.trim(), startX, y+38*S, p);
            p.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT);
            if (hasPhone) cv.drawText(phone.trim(), endX, y+38*S, p);
        }
        y += 34*S + extraRow;
        p.setColor(id); p.setStrokeWidth(2.2f*S); cv.drawLine(M,y,W-M,y,p); p.setStrokeWidth(1);
        y += 16*S;
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(AppFontHelper.getAppTypeface(c,true)); p.setColor(Color.parseColor("#111827")); p.setTextSize(17*S);
        cv.drawText(title, W/2f, y+12*S, p);
        p.setTypeface(AppFontHelper.getAppTypeface(c,false)); p.setColor(Color.parseColor("#6B7280")); p.setTextSize(9*S);
        cv.drawText(period, W/2f, y+26*S, p);
        return y+34*S;
    }

    private static float drawKpis(Context c, Canvas cv, int W, int M, float S, int id, boolean rtl, List<KpiItem> kpis, KpiItem highlight, float y){
        int n=Math.min(4,kpis.size()); if (n==0) return y;
        float usable=W-2*M, gap=8*S, cw=(usable-gap*(n-1))/n, ch=58*S;
        Paint q=new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i=0;i<n;i++){
            KpiItem k=kpis.get(i); if (k==null) continue;
            float x = rtl? (W-M-(i+1)*cw-i*gap) : (M+i*(cw+gap));
            boolean hl = (k==highlight);
            RectF r=new RectF(x,y,x+cw,y+ch);
            q.setStyle(Paint.Style.FILL); q.setColor(hl? blend(id,0.10f) : Color.parseColor("#F4F8F6")); cv.drawRoundRect(r,6*S,6*S,q);
            q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(hl?1.4f*S:0.8f*S); q.setColor(hl? id : Color.parseColor("#D8E5E0")); cv.drawRoundRect(r,6*S,6*S,q);
            q.setStyle(Paint.Style.FILL);
            float px = rtl? (x+cw-7*S):(x+7*S);
            TextPaint lp=tp(c,false,8.4f*S,Color.parseColor("#6B7280"));
            StaticLayout ll=sl(k.label,lp,(int)(cw-14*S), Layout.Alignment.ALIGN_NORMAL);
            cv.save(); cv.translate(x+7*S, y+6*S); ll.draw(cv); cv.restore();
            TextPaint vp=tp(c,true,15*S, hl? id : Color.parseColor("#111827")); vp.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT);
            cv.drawText(k.valueText, rtl? (x+7*S):(x+cw-7*S), y+30*S, vp);
            float by=y+38*S;
            if (k.badgeText!=null && !k.badgeText.isEmpty()){
                TextPaint bp=tp(c,true,7.4f*S, id); float bw=bp.measureText(k.badgeText)+10*S;
                float bx = rtl? (x+7*S):(x+cw-7*S-bw);
                RectF br=new RectF(bx,by,bx+bw,by+12*S);
                q.setColor(blend(id,0.16f)); cv.drawRoundRect(br,6*S,6*S,q);
                bp.setTextAlign(Paint.Align.CENTER); cv.drawText(k.badgeText, bx+bw/2, by+8.6f*S, bp);
                by+=14*S;
            }
            if (k.subText()!=null){ TextPaint sp2=tp(c,false,7.6f*S,Color.parseColor("#6B7280")); sp2.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT); cv.drawText(k.subText(), rtl? (x+7*S):(x+cw-7*S), by+8*S, sp2); }
        }
        return y+ch+8*S;
    }

    private static float drawInfoBar(Context c, Canvas cv, int W, int M, float S, String info, float y){
        float h=22*S; RectF r=new RectF(M,y,W-M,y+h);
        Paint q=new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(Color.parseColor("#F4F8F6")); cv.drawRoundRect(r,6*S,6*S,q);
        q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(0.8f*S); q.setColor(Color.parseColor("#D8E5E0")); cv.drawRoundRect(r,6*S,6*S,q);
        q.setStyle(Paint.Style.FILL);
        TextPaint t=tp(c,true,9*S,Color.parseColor("#111827")); t.setTextAlign(Paint.Align.CENTER);
        cv.drawText(info, W/2f, y+14*S, t);
        return y+h+8*S;
    }

    private static float drawChart(Context c, Canvas cv, int W, int M, float S, int id, FinancialReportPayload p, float y){
        float h=120*S; RectF box=new RectF(M,y,W-M,y+h);
        Paint q=new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(Color.WHITE); cv.drawRoundRect(box,6*S,6*S,q);
        q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(0.8f*S); q.setColor(Color.parseColor("#D8E5E0")); cv.drawRoundRect(box,6*S,6*S,q);
        q.setStyle(Paint.Style.FILL);
        TextPaint tt=tp(c,true,9.5f*S,Color.parseColor("#111827")); tt.setTextAlign(Paint.Align.CENTER);
        cv.drawText(p.chartTitle!=null? p.chartTitle:"", W/2f, y+13*S, tt);
        float left=M+14*S, right=W-M-14*S, top=y+24*S, bottom=y+h-20*S;
        float max=1; for (ChartSeries s: p.chartSeries) for (Float v: s.values) max=Math.max(max,v);
        q.setStrokeWidth(0.5f*S); q.setColor(Color.parseColor("#E3EBE7"));
        for (int g=0;g<=3;g++){ float gy=bottom-(bottom-top)*g/3f; cv.drawLine(left,gy,right,gy,q); }
        int n=Math.max(1,p.chartLabels.size());
        for (ChartSeries s: p.chartSeries){
            int color=ContextCompat.getColor(c,s.colorRes);
            Path line=new Path(), fill=new Path();
            int m=s.values.size(); if (m==0) continue;
            float[] xs=new float[m], ys=new float[m];
            for (int i=0;i<m;i++){ xs[i]= left+(right-left)*(m==1?0.5f:i/(float)(m-1)); ys[i]= bottom-(bottom-top)*(s.values.get(i)/max); }
            line.moveTo(xs[0],ys[0]); fill.moveTo(xs[0],bottom); fill.lineTo(xs[0],ys[0]);
            for (int i=1;i<m;i++){ float mx=(xs[i-1]+xs[i])/2; line.cubicTo(mx,ys[i-1],mx,ys[i],xs[i],ys[i]); fill.cubicTo(mx,ys[i-1],mx,ys[i],xs[i],ys[i]); }
            fill.lineTo(xs[m-1],bottom); fill.close();
            Paint fp=new Paint(Paint.ANTI_ALIAS_FLAG); fp.setShader(new LinearGradient(0,top,0,bottom, (color&0x00FFFFFF)|0x55000000, (color&0x00FFFFFF)|0x00000000, Shader.TileMode.CLAMP));
            cv.drawPath(fill,fp);
            Paint lp=new Paint(Paint.ANTI_ALIAS_FLAG); lp.setStyle(Paint.Style.STROKE); lp.setStrokeWidth(1.8f*S); lp.setColor(color); cv.drawPath(line,lp);
            Paint dp=new Paint(Paint.ANTI_ALIAS_FLAG); dp.setColor(color);
            for (int i=0;i<m;i++) cv.drawCircle(xs[i],ys[i],2.4f*S,dp);
        }
        TextPaint xl=tp(c,false,7.4f*S,Color.parseColor("#6B7280")); xl.setTextAlign(Paint.Align.CENTER);
        int step=Math.max(1,n/4);
        for (int i=0;i<n;i+=step){ float xx= left+(right-left)*(n==1?0.5f:i/(float)(n-1)); cv.drawText(p.chartLabels.get(i), xx, bottom+12*S, xl); }
        return y+h+8*S;
    }

    private static float drawTableHeader(Context c, Canvas cv, Paint p, int W, int M, float S, int id, boolean rtl, List<Col> cols, float[] colX, float[] colW, float hdrH, float y, boolean indent){
        p.setColor(id); cv.drawRect(M,y,W-M,y+hdrH,p);
        TextPaint hp=tp(c,true,9*S,Color.WHITE);
        for (int i=0;i<cols.size();i++){
            int a=cols.get(i).align; float tx; float cw2=colW[i], cx2=colX[i];
            if (indent && i==0){ cw2-=42.5f*S; if(!rtl) cx2+=42.5f*S; }
            if (a==1){ hp.setTextAlign(Paint.Align.CENTER); tx=cx2+cw2/2; }
            else if (a==2){ hp.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT); tx=rtl? (colX[i]+6*S):(colX[i]+colW[i]-6*S); }
            else { hp.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT); tx=rtl? (colX[i]+colW[i]-6*S):(colX[i]+6*S); }
            cv.drawText(cols.get(i).title, tx, y+hdrH*0.68f, hp);
        }
        return y+hdrH;
    }

    private static float drawRow(Context c, Canvas cv, Paint p, int W, int M, float S, int id, boolean rtl, List<Col> cols, float[] colX, float[] colW, Row row, float rh, float padV, int idx, float y, TextPaint cellP, boolean indent){
        if (row.type==GROUP){
            p.setColor(blend(id,0.10f)); cv.drawRect(M,y,W-M,y+rh,p);
            TextPaint g=tp(c,true,9.6f*S,Color.parseColor("#111827")); g.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
            cv.drawText(row.v[0], rtl? (W-M-6*S):(M+6*S), y+rh*0.7f, g);
            return y+rh;
        }
        if (row.type==GRAND || row.type==MID){
            int bg = row.type==GRAND? id : blend(id,0.65f);
            p.setColor(bg); cv.drawRect(M,y,W-M,y+rh,p);
            TextPaint g=tp(c,true,9.6f*S,Color.WHITE);
            for (int i=0;i<cols.size();i++){
                String v=i<row.v.length? row.v[i]:"";
                if (cols.get(i).align==0){ g.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT); cv.drawText(v, rtl? (colX[i]+colW[i]-6*S):(colX[i]+6*S), y+rh*0.7f, g); }
                else { g.setTextAlign(Paint.Align.CENTER); cv.drawText(v, colX[i]+colW[i]/2, y+rh*0.7f, g);
                    if (row.type==GRAND && i>0 && !v.isEmpty()){ p.setColor(Color.WHITE); p.setStrokeWidth(0.9f*S); float uw=Math.min(colW[i]-10*S, g.measureText(v)); float cx=colX[i]+colW[i]/2; cv.drawLine(cx-uw/2,y+rh*0.82f,cx+uw/2,y+rh*0.82f,p); cv.drawLine(cx-uw/2,y+rh*0.82f+2*S,cx+uw/2,y+rh*0.82f+2*S,p); p.setStrokeWidth(1); }
                }
            }
            return y+rh;
        }
        if (row.type==SUBTOTAL){
            p.setColor(Color.parseColor("#F0F5F3")); cv.drawRect(M,y,W-M,y+rh,p);
            TextPaint g=tp(c,true,9.2f*S,Color.parseColor("#111827"));
            for (int i=0;i<cols.size();i++){ String v=i<row.v.length? row.v[i]:"";
                if (cols.get(i).align==0){ g.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT); cv.drawText(v, rtl? (colX[i]+colW[i]-6*S):(colX[i]+6*S), y+rh*0.7f, g); }
                else { g.setTextAlign(Paint.Align.CENTER); cv.drawText(v, colX[i]+colW[i]/2, y+rh*0.7f, g); } }
            p.setColor(Color.parseColor("#E1E9E6")); p.setStrokeWidth(0.5f*S); cv.drawLine(M,y,W-M,y,p); p.setStrokeWidth(1);
            return y+rh;
        }
        if (idx%2==1){ p.setColor(Color.parseColor("#F5F8F7")); cv.drawRect(M,y,W-M,y+rh,p); }
        p.setColor(Color.parseColor("#E1E9E6")); p.setStrokeWidth(0.5f*S);
        for (int i=0;i<cols.size();i++) cv.drawLine(colX[i],y,colX[i],y+rh,p);
        cv.drawLine(W-M,y,W-M,y+rh,p); p.setStrokeWidth(1);
        for (int i=0;i<cols.size();i++){
            float cw2=colW[i], cx2=colX[i];
            if (indent && i==0){ cw2-=42.5f*S; if(!rtl) cx2+=42.5f*S; }
            StaticLayout l=sl(cellText(row,i), cellP, (int)(cw2-8*S), alignFor(cols.get(i).align,rtl));
            cv.save(); cv.translate(cx2+4*S, y+padV); l.draw(cv); cv.restore();
        }
        p.setColor(Color.parseColor("#E1E9E6")); p.setStrokeWidth(0.5f*S); cv.drawLine(M,y+rh,W-M,y+rh,p); p.setStrokeWidth(1);
        return y+rh;
    }

    private static float drawWords(Context c, Canvas cv, int W, int M, float S, String words, float y){
        float h=22*S; RectF r=new RectF(M,y,W-M,y+h);
        Paint q=new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(Color.parseColor("#F4F8F6")); cv.drawRoundRect(r,6*S,6*S,q);
        q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(0.7f*S); q.setColor(Color.parseColor("#D8E5E0")); cv.drawRoundRect(r,6*S,6*S,q);
        q.setStyle(Paint.Style.FILL);
        TextPaint t=tp(c,false,8.6f*S,Color.parseColor("#374151")); t.setTextAlign(rtl(c)? Paint.Align.RIGHT:Paint.Align.LEFT);
        String txt=words; float maxW=W-2*M-16*S;
        if (t.measureText(txt)>maxW){ int n=t.breakText(txt,true,maxW-t.measureText(".."),null); txt=txt.substring(0,Math.max(0,n))+".."; }
        cv.drawText(txt, rtl(c)? (W-M-8*S):(M+8*S), y+14*S, t);
        return y+h+10*S;
    }

    private static float drawSignature(Context c, Canvas cv, int W, int M, float S, int id, boolean rtl, float y){
        PrefsManager prefs=PrefsManager.getInstance(c);
        float lineY=y+34*S;
        Paint lp=new Paint(Paint.ANTI_ALIAS_FLAG); lp.setColor(Color.parseColor("#9CA3AF")); lp.setStrokeWidth(0.8f*S);
        float seg=(W-2*M)/3f;
        cv.drawLine(M+seg*0.1f,lineY,M+seg*0.9f,lineY,lp);
        cv.drawLine(W-M-seg*0.9f,lineY,W-M-seg*0.1f,lineY,lp);
        TextPaint t=tp(c,false,9*S,Color.parseColor("#374151")); t.setTextAlign(Paint.Align.CENTER);
        cv.drawText(c.getString(R.string.pdf2_sig_accountant), rtl? (W-M-seg/2):(M+seg/2), lineY+14*S, t);
        cv.drawText(c.getString(R.string.pdf2_sig_manager), rtl? (M+seg/2):(W-M-seg/2), lineY+14*S, t);
        String stamp=prefs.getBoolean(PrefsManager.KEY_SHOW_STAMP_ON_STATEMENT,true)? PrefsManager.getInstance(c).getString(PrefsManager.KEY_STAMP_PATH,"") : "";
        if (!stamp.isEmpty()){ Bitmap b=BitmapFactory.decodeFile(stamp); if (b!=null){ Bitmap sc=Bitmap.createScaledBitmap(b,(int)(70*S),(int)(70*S),true); cv.drawBitmap(sc, W/2f-35*S, lineY-40*S, lp); } }
        return lineY+22*S;
    }

    private static void drawQr(Context c, Canvas cv, int W, int M, float S, String text, float y){
        if (!PrefsManager.getInstance(c).getBoolean(PrefsManager.KEY_PRINT_QR,true)) return;
        try {
            Class<?> writer=com.google.zxing.qrcode.QRCodeWriter.class;
            Class<?> fmt=Class.forName("com.google.zxing.BarcodeFormat");
            Object qrFmt=Enum.valueOf((Class<Enum>)fmt,"QR_CODE");
            Object matrix=writer.getMethod("encode",String.class,fmt,int.class,int.class).invoke(writer.newInstance(),text,qrFmt,84,84);
            int mw=(Integer)matrix.getClass().getMethod("getWidth").invoke(matrix);
            int mh=(Integer)matrix.getClass().getMethod("getHeight").invoke(matrix);
            java.lang.reflect.Method get=matrix.getClass().getMethod("get",int.class,int.class);
            float cell= (60*S)/mw; float qx= rtl(c)? M : (W-M-60*S); float qy= y-70*S;
            Paint qp=new Paint(); qp.setColor(Color.parseColor("#111827"));
            for (int a=0;a<mw;a++) for (int b=0;b<mh;b++) if ((Boolean)get.invoke(matrix,a,b)) cv.drawRect(qx+a*cell,qy+b*cell,qx+(a+1)*cell,qy+(b+1)*cell,qp);
        } catch (Throwable ignored){ }
    }

    private static void drawFooter(Context c, Canvas cv, int W, int H, int M, float S, int id, boolean rtl, int page, int total){
        if (!PrefsManager.getInstance(c).getBoolean(PrefsManager.KEY_PRINT_FOOTER,true)) return;
        float y=H-M-6*S;
        Paint lp=new Paint(Paint.ANTI_ALIAS_FLAG); lp.setColor(Color.parseColor("#D5DDD9")); lp.setStrokeWidth(0.7f*S); cv.drawLine(M,y-12*S,W-M,y-12*S,lp);
        TextPaint t=tp(c,false,8*S,Color.parseColor("#6B7280")); t.setTextAlign(Paint.Align.CENTER);
        String user="";
        try { com.hpp.accountantpro.data.entities.User u=com.hpp.accountantpro.utils.SessionManager.getInstance(c).getCurrentUser(); if(u!=null&&u.fullName!=null) user=u.fullName; } catch(Throwable ignored){}
        t.setTextAlign(rtl? Paint.Align.RIGHT:Paint.Align.LEFT);
        cv.drawText(c.getString(R.string.pdf2_footer_user, user.isEmpty()? "-" : user), rtl? (W-M):M, y, t);
        t.setTextAlign(Paint.Align.CENTER);
        cv.drawText(c.getString(R.string.pdf2_footer_page,page,total), W/2f, y, t);
        t.setTextAlign(rtl? Paint.Align.LEFT:Paint.Align.RIGHT);
        String fmsg=PrefsManager.getInstance(c).getString(PrefsManager.KEY_INVOICE_FOOTER_MSG,"");
        cv.drawText(fmsg.trim().isEmpty()? c.getString(R.string.pdf2_footer_exported) : fmsg.trim(), rtl? M:(W-M), y, t);
    }

    private static File save(Context c, PdfDocument doc, String title){
        try {
            File base=c.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS); if (base==null) base=c.getCacheDir();
            File dir=new File(base,"Reports"); if (!dir.exists()) dir.mkdirs();
            String safe=title.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]","_");
            File file=new File(dir, safe+"_"+System.currentTimeMillis()+".pdf");
            try (FileOutputStream fos=new FileOutputStream(file)){ doc.writeTo(fos); }
            doc.close(); return file;
        } catch (Exception e){ try{doc.close();}catch(Exception ignored){} return null; }
    }
}
