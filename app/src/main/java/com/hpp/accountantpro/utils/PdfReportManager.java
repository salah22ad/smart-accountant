package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.R;
import android.view.View;
import android.text.TextUtils;
import android.content.res.Configuration;
import androidx.core.os.LocaleListCompat;
import androidx.appcompat.app.AppCompatDelegate;
import java.util.ArrayList;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.Environment;
import android.widget.Toast;
import com.hpp.accountantpro.data.dao.ReportsDao;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Date;
import java.util.List;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.models.TransactionRow;
import java.text.SimpleDateFormat;
import java.util.Locale;
import android.os.Looper;
import androidx.annotation.Nullable;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.enums.InvoiceType;
import java.util.HashMap;
import java.util.Map;
public class PdfReportManager {

    private static Locale resolveActiveLocale(Context base) {
        try {
            LocaleListCompat appLocales = AppCompatDelegate.getApplicationLocales();
            if (!appLocales.isEmpty() && appLocales.get(0) != null) {
                return appLocales.get(0);
            }
        } catch (Exception ignored) {}
        return base.getResources().getConfiguration().getLocales().get(0);
    }

    private static Context resolveLocalizedContext(Context base) {
        Locale locale = resolveActiveLocale(base);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    private PaperSize activePaperSize = PaperSize.A4;


    private final Context context;
    private final PrefsManager prefs;
    
    // أبعاد A4 القياسية (72 DPI)
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 40;

    public PdfReportManager(Context context) {
        this.context = resolveLocalizedContext(context);
        this.prefs = new PrefsManager(context);
    }

    private boolean isRtl() {
        Locale loc = resolveActiveLocale(context);
        return TextUtils.getLayoutDirectionFromLocale(loc) == View.LAYOUT_DIRECTION_RTL;
    }

    private String getLocalizedShopName() {
        String ar = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, "").trim();
        String en = prefs.getString(PrefsManager.KEY_SHOP_NAME_EN, "").trim();
        if (isRtl()) return !ar.isEmpty() ? ar : (!en.isEmpty() ? en : context.getString(R.string.app_name));
        return !en.isEmpty() ? en : (!ar.isEmpty() ? ar : context.getString(R.string.app_name));
    }


    public void createReportPdf(String reportTitle, String[] headers, List<ReportsDao.ReportRow> data) {
        PdfDocument document = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create();
        
        // --- الصفحة الأولى ---
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        int currentY = MARGIN;

        // 1. رسم الترويسة
        currentY = drawHeader(canvas, paint, currentY, reportTitle);

        // 2. رسم الجدول
        // ملاحظة: في التطبيق الفعلي يجب التعامل مع تعدد الصفحات (Pagination) هنا
        drawTable(canvas, paint, currentY, headers, data);

        // 3. رسم التذييل
        drawFooter(canvas, paint);

        document.finishPage(page);
        savePdf(document, reportTitle);
    }

    private int drawHeader(Canvas canvas, Paint paint, int startY, String title) {
        int y = startY;
        boolean rtl = isRtl();
        boolean showHeader = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER, true);
        boolean showName = showHeader && prefs.getBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME, true);
        boolean showPhone = showHeader && prefs.getBoolean(PrefsManager.KEY_PRINT_PHONE, true);
        boolean showAddress = showHeader && prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS, true);
        int curWidth = (activePaperSize != null ? activePaperSize.width : PaperSize.A4.width);

        boolean showLogo = prefs.getBoolean(PrefsManager.KEY_PRINT_LOGO, true);
        String logoPath = showLogo ? prefs.getString(PrefsManager.KEY_LOGO_PATH) : "";
        if (logoPath != null && !logoPath.isEmpty()) {
            Bitmap logo = BitmapFactory.decodeFile(logoPath);
            if (logo != null) {
                Bitmap scaled = Bitmap.createScaledBitmap(logo, 72, 72, false);
                float logoX = rtl ? (curWidth - MARGIN - 72) : MARGIN;
                canvas.drawBitmap(scaled, logoX, y, paint);
            }
        }

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Color.BLACK);

        if (showName) {
            paint.setTextSize(18);
            paint.setFakeBoldText(true);
            canvas.drawText(getLocalizedShopName(), curWidth / 2f, y + 26, paint);
        }

        if (showPhone) {
            String phone = (prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER, true) && prefs.getBoolean(PrefsManager.KEY_PRINT_PHONE, true)) ? prefs.getString(PrefsManager.KEY_MOBILE, "").trim() : "";
            if (!phone.isEmpty()) {
                paint.setTextSize(11);
                paint.setFakeBoldText(false);
                canvas.drawText(phone, curWidth / 2f, y + 46, paint);
            }
        }

        if (showAddress) {
            String addr = (prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER, true) && prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS, true)) ? prefs.getString(PrefsManager.KEY_ADDRESS, "").trim() : "";
            if (!addr.isEmpty()) {
                paint.setTextSize(10);
                paint.setFakeBoldText(false);
                paint.setColor(Color.DKGRAY);
                canvas.drawText(addr, curWidth / 2f, y + 62, paint);
            }
        }

        y += 96;
        paint.setColor(Color.parseColor("#006C50"));
        paint.setTextSize(20);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(title != null ? title : "", curWidth / 2f, y, paint);

        paint.setColor(Color.GRAY);
        paint.setTextSize(10);
        paint.setFakeBoldText(false);
        String dateStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (rtl) {
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, MARGIN, y, paint);
        } else {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, curWidth - MARGIN, y, paint);
        }

        paint.setStrokeWidth(1);
        canvas.drawLine(MARGIN, y + 16, curWidth - MARGIN, y + 16, paint);

        return y + 40;
    }

    private void drawTable(Canvas canvas, Paint paint, int startY, String[] headers, List<ReportsDao.ReportRow> data) {
        int y = startY;
        int rowHeight = 30;
        
        // إعداد الأعمدة (يمين - وسط - يسار)
        int col1X = PAGE_WIDTH - MARGIN; // الاسم (يمين)
        int col2X = PAGE_WIDTH / 2;      // العدد (وسط)
        int col3X = MARGIN + 20;         // القيمة (يسار)

        // رسم العناوين
        paint.setColor(Color.DKGRAY);
        paint.setTextSize(14);
        paint.setFakeBoldText(true);
        
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(headers[0], col1X, y, paint);
        
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(headers[1], col2X, y, paint);
        
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(headers[2], col3X, y, paint);

        y += 15;
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 25;

        // رسم البيانات
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(false);

        for (ReportsDao.ReportRow row : data) {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(row.name != null ? row.name : "-", col1X, y, paint);
            
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(String.valueOf((int)row.count), col2X, y, paint);
            
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(UIHelper.formatSmartAmount(row.total), col3X, y, paint);
            
            y += rowHeight;
            if (y > PAGE_HEIGHT - 100) break; // توقف عند نهاية الصفحة
        }
    }

    private void drawFooter(Canvas canvas, Paint paint) {
        int y = PAGE_HEIGHT - 50;
        
        // العنوان في التذييل
        if (prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS, true)) {
            paint.setColor(Color.GRAY);
            paint.setTextSize(10);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(prefs.getString(PrefsManager.KEY_ADDRESS), PAGE_WIDTH / 2, y, paint);
        }

        // الختم
        if (prefs.getBoolean(PrefsManager.KEY_SHOW_STAMP_ON_STATEMENT, false)) {
            String stampPath = prefs.getString(PrefsManager.KEY_STAMP_PATH);
            if (!stampPath.isEmpty()) {
                Bitmap stamp = BitmapFactory.decodeFile(stampPath);
                if (stamp != null) {
                    Bitmap scaled = Bitmap.createScaledBitmap(stamp, 100, 50, false);
                    canvas.drawBitmap(scaled, MARGIN, y - 40, paint);
                }
            }
        }
    }

    private void showToastOnMain(String message, int duration) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                Toast.makeText(context.getApplicationContext(), message, duration).show());
    }

    public void shareQuote(android.app.Activity host,InvoiceHeader header,List<InvoiceDetailItem> rows,User seller,String customer){
        PaperSize paper="A5".equalsIgnoreCase(new PrefsManager(host).getPdfPaperSize())?PaperSize.A5:PaperSize.A4;
        File file=createInvoicePdfFile(header,rows,seller,customer,null,null,paper);
        if(file==null)return;
        android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(host,host.getPackageName()+".provider",file);
                host.runOnUiThread(()->{
                    if(host.isFinishing() || host.isDestroyed()) return;
                    android.content.Intent send=new android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("application/pdf").putExtra(android.content.Intent.EXTRA_STREAM,uri)
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    host.startActivity(android.content.Intent.createChooser(send,host.getString(R.string.invoice_type_quotation)));
                });
    }

    private void savePdf(PdfDocument document, String title) {
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();

            String safeTitle = (title != null ? title.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]", "_") : "Report");
            File file = new File(dir, safeTitle + "_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                document.writeTo(fos);
            }
            document.close();

            showToastOnMain(context.getString(R.string.msg_report_saved, file.getName()), Toast.LENGTH_LONG);
        } catch (Exception e) {
            try { document.close(); } catch (Exception ignored) {}
            e.printStackTrace();
            showToastOnMain(context.getString(R.string.err_save_failed, e.getMessage()), Toast.LENGTH_SHORT);
        }
    }
    public void printInvoice(InvoiceHeader header, List<InvoiceDetailItem> details, User user) {
        if (header == null || details == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            final Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            new Thread(() -> {
                String partnerName = null;
                List<Voucher> vouchers = null;
                Map<String, String> boxNames = new HashMap<>();
                try {
                    AppDatabase db = AppDatabase.getDatabase(appCtx);
                    if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                        Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                        if (partner != null) partnerName = partner.name;
                    }
                    vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
                    List<Box> boxes = db.boxDao().getAllBoxesSync();
                    if (boxes != null) {
                        for (Box b : boxes) {
                            if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                        }
                    }
                } catch (Exception ignored) {}
                printInvoice(header, details, user, partnerName, vouchers, boxNames);
            }).start();
            return;
        }
        String partnerName = null;
        List<Voucher> vouchers = null;
        Map<String, String> boxNames = new HashMap<>();
        try {
            AppDatabase db = AppDatabase.getDatabase(context);
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
            List<Box> boxes = db.boxDao().getAllBoxesSync();
            if (boxes != null) {
                for (Box b : boxes) {
                    if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                }
            }
        } catch (Exception ignored) {}
        printInvoice(header, details, user, partnerName, vouchers, boxNames);
    }

    public void printInvoice(InvoiceHeader header,
                             List<InvoiceDetailItem> details,
                             User user,
                             @Nullable String partnerName,
                             @Nullable List<Voucher> vouchers,
                             @Nullable Map<String, String> boxNames) {
        if (header == null || details == null) return;
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        String invType = header.type != null ? header.type : InvoiceType.SALES.name();
        boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                || InvoiceType.PURCHASE_RETURN.name().equals(invType);
        boolean quote=InvoiceType.QUOTATION.name().equals(invType);
        String docTitle;
        if(quote) docTitle=context.getString(R.string.invoice_type_quotation);
        else if (InvoiceType.PURCHASE.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_purchase_invoice);
        } else if (InvoiceType.SALES_RETURN.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_sales_return_invoice);
        } else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) {
            docTitle = context.getString(R.string.pdf_purchase_return_invoice);
        } else {
            docTitle = context.getString(R.string.pdf_sales_tax_invoice);
        }

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, docTitle);

        long invDate = header.date != null ? header.date : System.currentTimeMillis();
        String invNumber = header.invoiceNumber != null ? header.invoiceNumber : "-";
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

        paint.setColor(Color.BLACK);
        paint.setFakeBoldText(false);
        paint.setTextSize(12);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(quote?R.string.invoice_type_quotation:R.string.label_invoice_number_colon) + " " + invNumber, PAGE_WIDTH - MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + sdf.format(new Date(invDate)), PAGE_WIDTH - MARGIN, y + 20, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
        String partnerLabel = context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon);
        canvas.drawText(partnerLabel + " " + displayPartner, MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_user_colon) + " " + (user != null && user.fullName != null ? user.fullName : "-"), MARGIN, y + 20, paint);

        y += 48;
        if(quote){
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(context.getString(R.string.q98_until)+" "+sdf.format(new Date(header.dueDate)),PAGE_WIDTH-MARGIN,y,paint);
            y+=18;
            String terms=header.notes;
            while(terms!=null && !terms.isEmpty()){
                int n=paint.breakText(terms,true,PAGE_WIDTH-2*MARGIN,null);
                if(n<=0) break;
                canvas.drawText(terms.substring(0,n),PAGE_WIDTH-MARGIN,y,paint);
                terms=terms.substring(n);
                y+=16;
            }
            y+=12;
        }
        y = drawInvoiceTableHeader(canvas, paint, y);

        int col1 = PAGE_WIDTH - MARGIN;
        int col2 = PAGE_WIDTH / 2;
        int col3 = PAGE_WIDTH / 2 - 80;
        int col4 = MARGIN + 20;

        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(false);

        for (InvoiceDetailItem item : details) {
            if (y > PAGE_HEIGHT - 120) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
                y = drawInvoiceTableHeader(canvas, paint, y);
                paint.setColor(Color.BLACK);
                paint.setTextSize(11);
                paint.setFakeBoldText(false);
            }
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(item.productName != null ? item.productName : "-", col1, y, paint);

            paint.setTextAlign(Paint.Align.CENTER);
            String qtyWithUnit = UnitConversionHelper.formatQty(item.quantity)
                    + (item.unitName != null && !item.unitName.trim().isEmpty() ? (" " + item.unitName.trim()) : "");
            canvas.drawText(qtyWithUnit, col2, y, paint);
            canvas.drawText(UIHelper.formatSmartAmount(item.price), col3, y, paint);

            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(UIHelper.formatSmartAmount(item.total), col4, y, paint);
            y += 22;
        }

        if (y > PAGE_HEIGHT - 180) {
            drawStatementPageFooter(canvas, paint, pageNumber);
            document.finishPage(page);
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = MARGIN + 25;
        }

        y += 10;
        paint.setColor(Color.GRAY);
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 24;

        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.LEFT);

        canvas.drawText(context.getString(R.string.label_total_colon) + " " + UIHelper.formatSmartAmount(header.totalAmount), MARGIN, y, paint);
        y += 18;
        if (header.discountAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_discount_colon) + " " + UIHelper.formatSmartAmount(header.discountAmount), MARGIN, y, paint);
            y += 18;
        }
        if (header.taxAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_tax_colon) + " " + UIHelper.formatSmartAmount(header.taxAmount), MARGIN, y, paint);
            y += 18;
        }
        paint.setTextSize(14);
        paint.setColor(Color.parseColor("#006C50"));
        canvas.drawText(context.getString(R.string.label_net_colon) + " " + UIHelper.formatSmartAmount(header.netAmount), MARGIN, y, paint);
        y += 20;

        paint.setTextSize(12);
        paint.setColor(Color.DKGRAY);
        if(quote){
            drawStatementPageFooter(canvas,paint,pageNumber);
            document.finishPage(page);
            savePdf(document,"Quote_"+invNumber);
            return;
        }
        InvoicePaymentDisplayHelper.Summary paySummary =
                InvoicePaymentDisplayHelper.summarize(context, header, vouchers);
        String payBaseCur = paySummary.baseSymbol;
        paint.setTextSize(12);
        paint.setColor(Color.DKGRAY);
        if (paySummary.showExtendedSummary) {
            canvas.drawText(context.getString(R.string.label_total_tendered_colon) + " "
                    + UIHelper.formatSmartAmount(paySummary.totalTendered) + " " + payBaseCur, MARGIN, y, paint);
            y += 18;
        }
        canvas.drawText(context.getString(R.string.label_paid_colon) + " "
                + UIHelper.formatSmartAmount(header.paidAmount) + " " + payBaseCur, MARGIN, y, paint);
        y += 18;
        if (paySummary.totalChangeReturned > 0.009) {
            paint.setColor(Color.parseColor("#B45309"));
            canvas.drawText(context.getString(R.string.label_change_returned_colon) + " "
                    + UIHelper.formatSmartAmount(paySummary.totalChangeReturned) + " " + payBaseCur, MARGIN, y, paint);
            y += 18;
        }
        if (paySummary.creditedToAccount > 0.009) {
            paint.setColor(Color.parseColor("#047857"));
            int credRes = paySummary.isPurchase
                    ? R.string.label_credited_to_supplier_colon
                    : R.string.label_credited_to_account_colon;
            canvas.drawText(context.getString(credRes) + " "
                    + UIHelper.formatSmartAmount(paySummary.creditedToAccount) + " " + payBaseCur, MARGIN, y, paint);
            y += 18;
        }
        if (header.remainingAmount > 0.009) {
            paint.setColor(Color.parseColor("#DC2626"));
            canvas.drawText(context.getString(R.string.label_remaining_colon) + " "
                    + UIHelper.formatSmartAmount(header.remainingAmount) + " " + payBaseCur, MARGIN, y, paint);
            y += 20;
        }

        if (vouchers != null && !vouchers.isEmpty()) {
            y += 10;
            if (y > PAGE_HEIGHT - 120) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
            }
            paint.setColor(Color.parseColor("#EEF3F1"));
            canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 6, paint);
            paint.setColor(Color.BLACK);
            paint.setTextSize(11);
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(context.getString(R.string.label_payments_breakdown), PAGE_WIDTH - MARGIN - 4, y, paint);
            y += 22;
            paint.setFakeBoldText(false);
            paint.setTextSize(10);

            for (Voucher v : vouchers) {
                if (v == null) continue;
                if (y > PAGE_HEIGHT - 95) {
                    drawStatementPageFooter(canvas, paint, pageNumber);
                    document.finishPage(page);
                    pageNumber++;
                    page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                    canvas = page.getCanvas();
                    y = MARGIN + 25;
                    paint.setColor(Color.BLACK);
                    paint.setTextSize(10);
                    paint.setFakeBoldText(false);
                }
                String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId))
                        ? boxNames.get(v.boxId) : "-";
                String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty())
                        ? (" " + v.currencySymbol.trim()) : "";
                String chgSales = context.getString(R.string.voucher_change_prefix_sales);
                String chgPur = context.getString(R.string.voucher_change_prefix_purchase);
                boolean isChangeVoucher = v.description != null
                        && (v.description.startsWith(chgSales) || v.description.startsWith(chgPur));
                String rightText = vNum + "  |  " + (isChangeVoucher
                        ? (bName + " (" + context.getString(R.string.label_change_returned_short) + ")")
                        : bName);
                String sign = isChangeVoucher ? "-" : "";
                String leftText;
                if (v.exchangeRate > 0.0 && Math.abs(v.exchangeRate - 1.0) > 0.0001 && v.currencyAmount > 0.0) {
                    leftText = sign + UIHelper.formatSmartAmount(v.currencyAmount) + sym
                            + " (@ " + UIHelper.formatSmartAmount(v.exchangeRate) + ") = "
                            + UIHelper.formatSmartAmount(v.amount);
                } else {
                    leftText = sign + UIHelper.formatSmartAmount(v.amount) + sym;
                }
                paint.setColor(Color.BLACK);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(rightText, PAGE_WIDTH - MARGIN, y, paint);
                paint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(leftText, MARGIN, y, paint);
                y += 18;
            }
        }

        drawStatementPageFooter(canvas, paint, pageNumber);
        document.finishPage(page);
        savePdf(document, "Invoice_" + invNumber);
    }

    private int drawInvoiceTableHeader(Canvas canvas, Paint paint, int y) {
        int col1 = PAGE_WIDTH - MARGIN;
        int col2 = PAGE_WIDTH / 2;
        int col3 = PAGE_WIDTH / 2 - 80;
        int col4 = MARGIN + 20;

        paint.setColor(Color.LTGRAY);
        canvas.drawRect(MARGIN, y - 15, PAGE_WIDTH - MARGIN, y + 6, paint);
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);

        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.col_item), col1, y, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(context.getString(R.string.quantity), col2, y, paint);
        canvas.drawText(context.getString(R.string.price), col3, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.total), col4, y, paint);
        return y + 26;
    }


    public File createStatementPdf(String accountTitle, String accountCode, String periodLabel,
                                   List<TransactionRow> rows, double totalDebit, double totalCredit, double netBalance) {
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, context.getString(R.string.account_statement) + " - " + accountTitle);

        paint.setColor(Color.DKGRAY);
        paint.setTextSize(11);
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.label_code_colon) + " " + accountCode, PAGE_WIDTH - MARGIN, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(periodLabel, MARGIN, y, paint);
        y += 22;

        // عناوين الجدول
        y = drawStatementTableHeader(canvas, paint, y);

        paint.setColor(Color.BLACK);
        paint.setTextSize(10);
        paint.setFakeBoldText(false);

        for (TransactionRow row : rows) {
            if (y > PAGE_HEIGHT - 95) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 20;
                y = drawStatementTableHeader(canvas, paint, y);
                paint.setColor(Color.BLACK);
                paint.setTextSize(10);
                paint.setFakeBoldText(false);
            }

            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(row.date > 0 ? sdf.format(new Date(row.date)) : "-", PAGE_WIDTH - MARGIN, y, paint);

            String desc = row.description != null ? row.description : "-";
            if (desc.length() > 30) desc = desc.substring(0, 27) + "...";
            canvas.drawText(desc, PAGE_WIDTH - MARGIN - 75, y, paint);

            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(UIHelper.formatSmartAmount(row.debit), 215, y, paint);
            canvas.drawText(UIHelper.formatSmartAmount(row.credit), 140, y, paint);

            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(UIHelper.formatSmartAmount(row.balance), MARGIN, y, paint);

            y += 22;
        }

        // سطر الإجماليات النهائي
        if (y > PAGE_HEIGHT - 120) {
            drawStatementPageFooter(canvas, paint, pageNumber);
            document.finishPage(page);
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = MARGIN + 30;
        }

        paint.setColor(Color.GRAY);
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 22;
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.total_debit) + ": " + UIHelper.formatSmartAmount(totalDebit), MARGIN, y, paint);
        y += 18;
        canvas.drawText(context.getString(R.string.total_credit) + ": " + UIHelper.formatSmartAmount(totalCredit), MARGIN, y, paint);
        y += 20;
        paint.setColor(Color.parseColor("#006C50"));
        paint.setTextSize(14);
        canvas.drawText(context.getString(R.string.net_balance) + ": " + UIHelper.formatSmartAmount(netBalance), MARGIN, y, paint);

        drawStatementPageFooter(canvas, paint, pageNumber);
        document.finishPage(page);

        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, "Statement_" + System.currentTimeMillis() + ".pdf");
            FileOutputStream fos = new FileOutputStream(file);
            document.writeTo(fos);
            fos.close();
            document.close();
            showToastOnMain(context.getString(R.string.msg_statement_exported, file.getName()), Toast.LENGTH_LONG);
            return file;
        } catch (Exception e) {
            document.close();
            e.printStackTrace();
            showToastOnMain(context.getString(R.string.err_save_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }

    private int drawStatementTableHeader(Canvas canvas, Paint paint, int y) {
        paint.setColor(Color.parseColor("#EEF3F1"));
        canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 8, paint);
        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(true);

        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.col_date), PAGE_WIDTH - MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.description), PAGE_WIDTH - MARGIN - 75, y, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(context.getString(R.string.debit_short), 215, y, paint);
        canvas.drawText(context.getString(R.string.credit_short_label), 140, y, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.col_balance), MARGIN, y, paint);
        return y + 26;
    }

    private void drawStatementPageFooter(Canvas canvas, Paint paint, int pageNumber) {
        drawDocumentFooter(canvas, paint, activePaperSize != null ? activePaperSize : PaperSize.A4, pageNumber);
    }


    public File createReportPdfFile(String reportTitle, String[] headers, List<ReportsDao.ReportRow> data) {
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder((activePaperSize != null ? activePaperSize.width : PaperSize.A4.width), (activePaperSize != null ? activePaperSize.height : PaperSize.A4.height), pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, reportTitle);
        y = drawReportHeaders(canvas, paint, y, headers);

        int col1X = (activePaperSize != null ? activePaperSize.width : PaperSize.A4.width) - MARGIN;
        int col2X = (activePaperSize != null ? activePaperSize.width : PaperSize.A4.width) / 2;
        int col3X = MARGIN + 20;

        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(false);

        for (ReportsDao.ReportRow row : data) {
            if (y > (activePaperSize != null ? activePaperSize.height : PaperSize.A4.height) - 95) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder((activePaperSize != null ? activePaperSize.width : PaperSize.A4.width), (activePaperSize != null ? activePaperSize.height : PaperSize.A4.height), pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
                y = drawReportHeaders(canvas, paint, y, headers);
                paint.setColor(Color.BLACK);
                paint.setTextSize(11);
                paint.setFakeBoldText(false);
            }

            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(row.name != null ? row.name : "-", col1X, y, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(String.format(Locale.US, "%,.2f", row.count), col2X, y, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(String.format(Locale.US, "%,.2f", row.total), col3X, y, paint);
            y += 24;
        }

        drawStatementPageFooter(canvas, paint, pageNumber);
        document.finishPage(page);

        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            String safeTitle = reportTitle.replaceAll("[^A-Za-z0-9\\u0600-\\u06FF_-]", "_");
            File file = new File(dir, safeTitle + "_" + System.currentTimeMillis() + ".pdf");
            FileOutputStream fos = new FileOutputStream(file);
            document.writeTo(fos);
            fos.close();
            document.close();
            showToastOnMain(context.getString(R.string.msg_report_saved, file.getName()), Toast.LENGTH_LONG);
            return file;
        } catch (Exception e) {
            document.close();
            e.printStackTrace();
            showToastOnMain(context.getString(R.string.err_save_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }

    private int drawReportHeaders(Canvas canvas, Paint paint, int y, String[] headers) {
        int col1X = PAGE_WIDTH - MARGIN;
        int col2X = PAGE_WIDTH / 2;
        int col3X = MARGIN + 20;
        paint.setColor(Color.parseColor("#EEF3F1"));
        canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 8, paint);
        paint.setColor(Color.DKGRAY);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(headers[0], col1X, y, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(headers[1], col2X, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(headers[2], col3X, y, paint);
        return y + 26;
    }

    public enum PaperSize {
        A4(595, 842, 36, 1.0f),
        A5(420, 595, 24, 0.82f);

        public final int width;
        public final int height;
        public final int margin;
        public final float scale;

        PaperSize(int width, int height, int margin, float scale) {
            this.width = width;
            this.height = height;
            this.margin = margin;
            this.scale = scale;
        }
    }

    /**
     * تذييل الصفحة الموحّد للطباعة المكتبية (A4 / A5):
     * - الطرف الأول (يمين في RTL / يسار في LTR): "تم الإنشاء بواسطة تطبيق {app_name}"
     * - الوسط: رقم الصفحة
     * - الطرف الآخر: تاريخ ووقت الطباعة (Locale.US)
     */
    private void drawDocumentFooter(Canvas canvas, Paint paint, PaperSize size, int pageNumber) {
        boolean rtl = isRtl();
        int w = size.width;
        int h = size.height;
        int m = size.margin;
        int lineY = h - m - 18;
        int textY = h - m - 4;

        int savedColor = paint.getColor();
        float savedSize = paint.getTextSize();
        boolean savedBold = paint.isFakeBoldText();
        Paint.Align savedAlign = paint.getTextAlign();

        paint.setColor(Color.parseColor("#D5DDD9"));
        paint.setStrokeWidth(0.8f);
        canvas.drawLine(m, lineY, w - m, lineY, paint);

        paint.setColor(Color.parseColor("#6B7280"));
        paint.setTextSize(8.2f * size.scale);
        paint.setFakeBoldText(false);

        String appName = context.getString(R.string.app_name);
        String createdBy = context.getString(R.string.pdf_footer_created_by_app, appName);
        String pageStr = context.getString(R.string.pdf_footer_page_fmt, pageNumber);
        String printedAt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());

        if (rtl) {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(createdBy, w - m, textY, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(printedAt, m, textY, paint);
        } else {
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(createdBy, m, textY, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(printedAt, w - m, textY, paint);
        }

        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(pageStr, w / 2f, textY, paint);

        paint.setColor(savedColor);
        paint.setTextSize(savedSize);
        paint.setFakeBoldText(savedBold);
        paint.setTextAlign(savedAlign);
    }


    public File createReportPdfFile(String title, String[] headers, List<ReportsDao.ReportRow> rows, PaperSize paperSize) {
        this.activePaperSize = (paperSize != null) ? paperSize : PaperSize.A4;
        try {
            return createReportPdfFile(title, headers, rows);
        } finally {
            this.activePaperSize = PaperSize.A4;
        }
    }


    private String trimToWidth(Paint paint, String text, float maxWidth) {
        if (text == null) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        int n = paint.breakText(text, true, Math.max(10f, maxWidth - paint.measureText("..")), null);
        if (n <= 0) return "";
        return text.substring(0, n) + "..";
    }

    /**
     * ترويسة مطابقة للتصميم المقترح:
     * شعار في طرف البداية + بيانات المنشأة بجانبه + شريط عنوان ملوّن كامل العرض.
     */
    private int drawDesignedHeader(Canvas canvas, Paint paint, PaperSize size, String title, int bannerColor) {
        boolean rtl = isRtl();
        int w = size.width;
        int m = size.margin;
        float s = size.scale;
        int y = m;

        float logoSize = 50f * s;
        String logoPath = prefs.getString(PrefsManager.KEY_LOGO_PATH);
        boolean hasLogo = false;
        if (logoPath != null && !logoPath.isEmpty()) {
            Bitmap logo = BitmapFactory.decodeFile(logoPath);
            if (logo != null) {
                Bitmap scaled = Bitmap.createScaledBitmap(logo, Math.round(logoSize), Math.round(logoSize), true);
                float logoX = rtl ? (w - m - logoSize) : m;
                canvas.drawBitmap(scaled, logoX, y, paint);
                hasLogo = true;
            }
        }

        float textX = hasLogo
                ? (rtl ? (w - m - logoSize - 10f * s) : (m + logoSize + 10f * s))
                : (rtl ? (w - m) : m);
        paint.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        paint.setColor(Color.parseColor("#111827"));
        paint.setFakeBoldText(true);
        paint.setTextSize(15.5f * s);
        canvas.drawText(getLocalizedShopName(), textX, y + 17f * s, paint);

        paint.setFakeBoldText(false);
        paint.setColor(Color.parseColor("#4B5563"));
        paint.setTextSize(9.5f * s);
        String addr = prefs.getString(PrefsManager.KEY_ADDRESS, "").trim();
        String phone = prefs.getString(PrefsManager.KEY_MOBILE, "").trim();
        float infoY = y + 32f * s;
        if (!addr.isEmpty()) {
            canvas.drawText(addr, textX, infoY, paint);
            infoY += 13f * s;
        }
        if (!phone.isEmpty()) {
            canvas.drawText(phone, textX, infoY, paint);
        }

        y += Math.round(58f * s);
        float bannerH = 27f * s;
        paint.setColor(bannerColor);
        canvas.drawRoundRect(new android.graphics.RectF(m, y, w - m, y + bannerH), 4f * s, 4f * s, paint);
        paint.setColor(Color.WHITE);
        paint.setFakeBoldText(true);
        paint.setTextSize(12.5f * s);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(title != null ? title : "", w / 2f, y + bannerH * 0.68f, paint);

        return y + Math.round(bannerH + 12f * s);
    }

    private void drawSignatureBoxes(Canvas canvas, Paint paint, PaperSize size, int y) {
        boolean rtl = isRtl();
        int w = size.width;
        int m = size.margin;
        float s = size.scale;
        int usable = w - (m * 2);
        float gap = 10f * s;
        float boxW = (usable - gap * 2) / 3f;
        float boxH = 44f * s;

        String[] labels = new String[] {
                context.getString(R.string.pdf_sig_receiver),
                context.getString(R.string.pdf_sig_delivered_by),
                context.getString(R.string.pdf_sig_accountant)
        };

        for (int i = 0; i < 3; i++) {
            float xLeft = rtl ? (w - m - (i + 1) * boxW - i * gap) : (m + i * (boxW + gap));
            android.graphics.RectF rect = new android.graphics.RectF(xLeft, y, xLeft + boxW, y + boxH);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.8f);
            paint.setColor(Color.parseColor("#CBD5E1"));
            canvas.drawRoundRect(rect, 3f * s, 3f * s, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.parseColor("#F1F5F9"));
            canvas.drawRect(xLeft + 1f, y + 1f, xLeft + boxW - 1f, y + 16f * s, paint);

            paint.setColor(Color.parseColor("#334155"));
            paint.setFakeBoldText(true);
            paint.setTextSize(8.2f * s);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(labels[i], xLeft + boxW / 2f, y + 11.5f * s, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    public File createInvoicePdfFile(InvoiceHeader header,
                                     List<InvoiceDetailItem> details,
                                     User user,
                                     @Nullable String partnerName,
                                     @Nullable List<Voucher> vouchers,
                                     @Nullable Map<String, String> boxNames) {
        return createInvoicePdfFile(header, details, user, partnerName, vouchers, boxNames, PaperSize.A4);
    }

    public File createInvoicePdfFile(InvoiceHeader header,
                                     List<InvoiceDetailItem> details,
                                     User user,
                                     @Nullable String partnerName,
                                     @Nullable List<Voucher> vouchers,
                                     @Nullable Map<String, String> boxNames,
                                     PaperSize paperSize) {
        if (header == null) return null;
        if (details == null) details = java.util.Collections.emptyList();
        PaperSize size = (paperSize != null) ? paperSize : PaperSize.A4;
        boolean isA5 = (size == PaperSize.A5);
        boolean rtl = isRtl();
        int w = size.width;
        int h = size.height;
        int m = size.margin;
        float s = size.scale;
        int usable = w - m * 2;
        Paint.Align startAlign = rtl ? Paint.Align.RIGHT : Paint.Align.LEFT;
        Paint.Align endAlign = rtl ? Paint.Align.LEFT : Paint.Align.RIGHT;
        int startX = rtl ? (w - m) : m;
        int endX = rtl ? m : (w - m);

        String invType = header.type != null ? header.type : InvoiceType.SALES.name();
        boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                || InvoiceType.PURCHASE_RETURN.name().equals(invType);
        boolean isReturn = InvoiceType.SALES_RETURN.name().equals(invType)
                || InvoiceType.PURCHASE_RETURN.name().equals(invType);
        int bannerColor = isReturn ? Color.parseColor("#B45309") : Color.parseColor("#006C50");
        boolean quote=InvoiceType.QUOTATION.name().equals(invType);
        String docTitle;
        if(quote) docTitle=context.getString(R.string.invoice_type_quotation);
        else if (InvoiceType.PURCHASE.name().equals(invType)) docTitle = context.getString(R.string.pdf_purchase_invoice);
        else if (InvoiceType.SALES_RETURN.name().equals(invType)) docTitle = context.getString(R.string.pdf_sales_return_invoice);
        else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) docTitle = context.getString(R.string.pdf_purchase_return_invoice);
        else docTitle = context.getString(R.string.pdf_sales_tax_invoice);

        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(w, h, pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawDesignedHeader(canvas, paint, size, docTitle, bannerColor);

        String invNumber = header.invoiceNumber != null ? header.invoiceNumber : "-";
        long invDate = header.date != null ? header.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(invDate));
        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
        String partnerLabel = context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon);
        String userLabel = context.getString(R.string.label_user_colon) + " " + (user != null && user.fullName != null ? user.fullName : "-");

        // بطاقة البيانات الوصفية المؤطّرة (Metadata Box)
        float metaH = 38f * s;
        android.graphics.RectF metaRect = new android.graphics.RectF(m, y, w - m, y + metaH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#F8FAFC"));
        canvas.drawRoundRect(metaRect, 4f * s, 4f * s, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f);
        paint.setColor(Color.parseColor("#CBD5E1"));
        canvas.drawRoundRect(metaRect, 4f * s, 4f * s, paint);
        canvas.drawLine(w / 2f, y, w / 2f, y + metaH, paint);
        paint.setStyle(Paint.Style.FILL);

        float pad = 8f * s;
        paint.setColor(Color.parseColor("#111827"));
        paint.setTextSize(8.8f * s);
        paint.setFakeBoldText(false);
        paint.setTextAlign(startAlign);
        float col1X = rtl ? (w - m - pad) : (m + pad);
        float col2X = rtl ? (w / 2f - pad) : (w / 2f + pad);
        canvas.drawText(context.getString(quote?R.string.invoice_type_quotation:R.string.label_invoice_number_colon) + " " + invNumber, col1X, y + 15f * s, paint);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, col1X, y + 29f * s, paint);
        canvas.drawText(partnerLabel + " " + displayPartner, col2X, y + 15f * s, paint);
        canvas.drawText(userLabel, col2X, y + 29f * s, paint);

        y += Math.round(metaH + 12f * s);

        // تعريف نسب أعمدة الجدول الشبكي
        float[] weights = isA5
                ? new float[] { 0.07f, 0.37f, 0.14f, 0.16f, 0.10f, 0.16f }
                : new float[] { 0.06f, 0.32f, 0.11f, 0.10f, 0.12f, 0.09f, 0.08f, 0.12f };
        String[] headers = isA5
                ? new String[] {
                        context.getString(R.string.pdf_col_index),
                        context.getString(R.string.col_item),
                        context.getString(R.string.quantity),
                        context.getString(R.string.price),
                        context.getString(R.string.pdf_col_discount),
                        context.getString(R.string.total)
                }
                : new String[] {
                        context.getString(R.string.pdf_col_index),
                        context.getString(R.string.col_item),
                        context.getString(R.string.pdf_col_unit),
                        context.getString(R.string.quantity),
                        context.getString(R.string.price),
                        context.getString(R.string.pdf_col_discount),
                        context.getString(R.string.pdf_col_tax),
                        context.getString(R.string.total)
                };

        float[] colLeft = new float[weights.length];
        float[] colW = new float[weights.length];
        float cursor = rtl ? (w - m) : m;
        for (int i = 0; i < weights.length; i++) {
            colW[i] = usable * weights[i];
            if (rtl) {
                colLeft[i] = cursor - colW[i];
                cursor -= colW[i];
            } else {
                colLeft[i] = cursor;
                cursor += colW[i];
            }
        }

        // دالة مساعدة لرسم رأس الجدول
        float hdrH = 22f * s;
        float rowH = 20f * s;
        Runnable drawTableHeader = null;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bannerColor);
        canvas.drawRect(m, y, w - m, y + hdrH, paint);
        paint.setColor(Color.WHITE);
        paint.setFakeBoldText(true);
        paint.setTextSize(8.2f * s);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < headers.length; i++) {
            canvas.drawText(headers[i], colLeft[i] + colW[i] / 2f, y + hdrH * 0.67f, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.6f);
        paint.setColor(Color.parseColor("#CBD5E1"));
        for (int i = 0; i < headers.length; i++) {
            canvas.drawRect(colLeft[i], y, colLeft[i] + colW[i], y + hdrH, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        y += Math.round(hdrH);

        // صفوف البنود المؤطّرة
        int rowIndex = 1;
        for (InvoiceDetailItem item : details) {
            if (y + rowH > h - m - 140f * s) {
                drawDocumentFooter(canvas, paint, size, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(w, h, pageNumber).create());
                canvas = page.getCanvas();
                y = quote ? drawDesignedHeader(canvas, paint, size, docTitle, bannerColor) : m + 10;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(bannerColor);
                canvas.drawRect(m, y, w - m, y + hdrH, paint);
                paint.setColor(Color.WHITE);
                paint.setFakeBoldText(true);
                paint.setTextSize(8.2f * s);
                paint.setTextAlign(Paint.Align.CENTER);
                for (int i = 0; i < headers.length; i++) {
                    canvas.drawText(headers[i], colLeft[i] + colW[i] / 2f, y + hdrH * 0.67f, paint);
                }
                y += Math.round(hdrH);
            }

            if (rowIndex % 2 == 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.parseColor("#F6F8F7"));
                canvas.drawRect(m, y, w - m, y + rowH, paint);
            }

            String name = item.productName != null ? item.productName : "-";
            String unit = (item.unitName != null && !item.unitName.trim().isEmpty()) ? item.unitName.trim() : "-";
            String qty = UnitConversionHelper.formatQty(item.quantity);
            String price = UIHelper.formatSmartAmount(item.price);
            String disc = "0";
            String tax = "0";
            String total = UIHelper.formatSmartAmount(item.total);

            String[] vals = isA5
                    ? new String[] { String.valueOf(rowIndex), name, qty + " " + unit, price, disc, total }
                    : new String[] { String.valueOf(rowIndex), name, unit, qty, price, disc, tax, total };

            paint.setStyle(Paint.Style.FILL);
            paint.setFakeBoldText(false);
            paint.setColor(Color.parseColor("#111827"));
            paint.setTextSize(8.2f * s);
            for (int i = 0; i < vals.length; i++) {
                if (i == 1) {
                    paint.setTextAlign(startAlign);
                    float tx = rtl ? (colLeft[i] + colW[i] - 5f * s) : (colLeft[i] + 5f * s);
                    canvas.drawText(trimToWidth(paint, vals[i], colW[i] - 10f * s), tx, y + rowH * 0.67f, paint);
                } else {
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText(vals[i], colLeft[i] + colW[i] / 2f, y + rowH * 0.67f, paint);
                }
            }

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.55f);
            paint.setColor(Color.parseColor("#CBD5E1"));
            for (int i = 0; i < vals.length; i++) {
                canvas.drawRect(colLeft[i], y, colLeft[i] + colW[i], y + rowH, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            y += Math.round(rowH);
            rowIndex++;
        }

        y += Math.round(12f * s);

        // بطاقة الإجماليات المؤطّرة + تفاصيل الدفعات المقابلة
        float sumW = usable * 0.43f;
        float sumLeft = rtl ? m : (w - m - sumW);
        float sumRight = sumLeft + sumW;
        float payW = usable * 0.54f;
        float payLeft = rtl ? (w - m - payW) : m;
        float payRight = payLeft + payW;

        InvoicePaymentDisplayHelper.Summary paySummary =
                InvoicePaymentDisplayHelper.summarize(context, header, vouchers);
        String payBaseCur = paySummary.baseSymbol;

        List<String[]> sumRows = new ArrayList<>();
        sumRows.add(new String[] { context.getString(R.string.label_total_colon), UIHelper.formatSmartAmount(header.totalAmount), "0" });
        sumRows.add(new String[] { context.getString(R.string.label_discount_colon), UIHelper.formatSmartAmount(header.discountAmount), "0" });
        sumRows.add(new String[] { context.getString(R.string.label_tax_colon), UIHelper.formatSmartAmount(header.taxAmount), "0" });
        sumRows.add(new String[] { context.getString(R.string.label_net_colon), UIHelper.formatSmartAmount(header.netAmount) + " " + payBaseCur, "1" });
        if(!quote){
        if (paySummary.showExtendedSummary) {
            sumRows.add(new String[] { context.getString(R.string.label_total_tendered_colon), UIHelper.formatSmartAmount(paySummary.totalTendered) + " " + payBaseCur, "0" });
        }
        sumRows.add(new String[] { context.getString(R.string.label_paid_colon), UIHelper.formatSmartAmount(header.paidAmount) + " " + payBaseCur, "0" });
        if (paySummary.totalChangeReturned > 0.009) {
            sumRows.add(new String[] { context.getString(R.string.label_change_returned_colon), UIHelper.formatSmartAmount(paySummary.totalChangeReturned) + " " + payBaseCur, "3" });
        }
        if (paySummary.creditedToAccount > 0.009) {
            int credRes = paySummary.isPurchase
                    ? R.string.label_credited_to_supplier_colon
                    : R.string.label_credited_to_account_colon;
            sumRows.add(new String[] { context.getString(credRes), UIHelper.formatSmartAmount(paySummary.creditedToAccount) + " " + payBaseCur, "4" });
        }
        if (header.remainingAmount > 0.009) {
            sumRows.add(new String[] { context.getString(R.string.label_remaining_colon), UIHelper.formatSmartAmount(header.remainingAmount) + " " + payBaseCur, "2" });
        }

        }
        float sRowH = 18.5f * s;
        int sy = y;
        for (String[] sr : sumRows) {
            boolean isNet = "1".equals(sr[2]);
            boolean isRem = "2".equals(sr[2]);
            boolean isChg = "3".equals(sr[2]);
            boolean isCred = "4".equals(sr[2]);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(isNet ? bannerColor : (isChg ? Color.parseColor("#FFFBEB") : (isCred ? Color.parseColor("#ECFDF5") : Color.parseColor("#FFFFFF"))));
            canvas.drawRect(sumLeft, sy, sumRight, sy + sRowH, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.6f);
            paint.setColor(isNet ? bannerColor : Color.parseColor("#CBD5E1"));
            canvas.drawRect(sumLeft, sy, sumRight, sy + sRowH, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setFakeBoldText(isNet || isRem || isChg || isCred);
            paint.setTextSize((isNet ? 9.3f : 8.2f) * s);
            paint.setColor(isNet ? Color.WHITE
                    : (isRem ? Color.parseColor("#DC2626")
                    : (isChg ? Color.parseColor("#B45309")
                    : (isCred ? Color.parseColor("#047857") : Color.parseColor("#111827")))));

            float lblX = rtl ? (sumRight - 7f * s) : (sumLeft + 7f * s);
            float valX = rtl ? (sumLeft + 7f * s) : (sumRight - 7f * s);
            paint.setTextAlign(startAlign);
            canvas.drawText(trimToWidth(paint, sr[0], sumW * 0.56f), lblX, sy + sRowH * 0.67f, paint);
            paint.setTextAlign(endAlign);
            canvas.drawText(trimToWidth(paint, sr[1], sumW * 0.40f), valX, sy + sRowH * 0.67f, paint);
            sy += Math.round(sRowH);
        }

        int py = y;
        boolean vouchersPaged = false;
        if (vouchers != null && !vouchers.isEmpty()) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.parseColor("#EEF3F1"));
            canvas.drawRect(payLeft, py, payRight, py + sRowH, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.6f);
            paint.setColor(Color.parseColor("#CBD5E1"));
            canvas.drawRect(payLeft, py, payRight, py + sRowH, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.parseColor("#111827"));
            paint.setFakeBoldText(true);
            paint.setTextSize(8.3f * s);
            paint.setTextAlign(startAlign);
            float pStart = rtl ? (payRight - 7f * s) : (payLeft + 7f * s);
            float pEnd = rtl ? (payLeft + 7f * s) : (payRight - 7f * s);
            canvas.drawText(context.getString(R.string.label_payments_breakdown), pStart, py + sRowH * 0.67f, paint);
            py += Math.round(sRowH);

            for (Voucher v : vouchers) {
                if (v == null) continue;
                boolean isChange = InvoicePaymentDisplayHelper.isChangeVoucher(context, header, v);
                boolean isForeign = InvoicePaymentDisplayHelper.isForeignVoucher(v);
                float rowHNow = isForeign ? (27f * s) : sRowH;

                if (py + rowHNow > h - m - 30f * s) {
                    drawDocumentFooter(canvas, paint, size, pageNumber);
                    document.finishPage(page);
                    pageNumber++;
                    page = document.startPage(new PdfDocument.PageInfo.Builder(w, h, pageNumber).create());
                    canvas = page.getCanvas();
                    py = m + 12;
                    vouchersPaged = true;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.parseColor("#EEF3F1"));
                    canvas.drawRect(payLeft, py, payRight, py + sRowH, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(Color.parseColor("#CBD5E1"));
                    canvas.drawRect(payLeft, py, payRight, py + sRowH, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.parseColor("#111827"));
                    paint.setFakeBoldText(true);
                    paint.setTextSize(8.3f * s);
                    paint.setTextAlign(startAlign);
                    canvas.drawText(context.getString(R.string.label_payments_breakdown), pStart, py + sRowH * 0.67f, paint);
                    py += Math.round(sRowH);
                }

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(isChange ? Color.parseColor("#FFFBEB") : Color.WHITE);
                canvas.drawRect(payLeft, py, payRight, py + rowHNow, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(0.55f);
                paint.setColor(Color.parseColor("#CBD5E1"));
                canvas.drawRect(payLeft, py, payRight, py + rowHNow, paint);
                paint.setStyle(Paint.Style.FILL);

                String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId)) ? boxNames.get(v.boxId) : "-";
                String typeTag = isChange
                        ? context.getString(R.string.label_change_returned_short)
                        : context.getString("PAYMENT".equalsIgnoreCase(v.type) ? R.string.label_voucher_payment_short : R.string.label_voucher_receipt_short);
                String leftLabel = vNum + " | " + bName + " (" + typeTag + ")";
                String amountText = InvoicePaymentDisplayHelper.formatVoucherAmount(context, v, isChange, payBaseCur);

                paint.setFakeBoldText(isChange);
                paint.setColor(isChange ? Color.parseColor("#B45309") : Color.parseColor("#1F2937"));
                paint.setTextSize(7.8f * s);
                float line1Y = isForeign ? (py + 11.5f * s) : (py + rowHNow * 0.67f);
                paint.setTextAlign(startAlign);
                canvas.drawText(trimToWidth(paint, leftLabel, payW * 0.62f), pStart, line1Y, paint);
                paint.setTextAlign(endAlign);
                canvas.drawText(trimToWidth(paint, amountText, payW * 0.34f), pEnd, line1Y, paint);

                if (isForeign) {
                    paint.setFakeBoldText(false);
                    paint.setColor(Color.parseColor("#4B5563"));
                    paint.setTextSize(7.1f * s);
                    paint.setTextAlign(startAlign);
                    String fxNote = InvoicePaymentDisplayHelper.formatForeignConversionNote(context, v, payBaseCur);
                    canvas.drawText(trimToWidth(paint, fxNote, payW - 14f * s), pStart, py + 22.5f * s, paint);
                }
                py += Math.round(rowHNow);
            }
        }

        int nextY = (vouchersPaged ? py : Math.max(sy, py)) + Math.round(8f * s);
        float tafH = 22f * s;
        if (nextY + tafH > h - m - 28f * s) {
            drawDocumentFooter(canvas, paint, size, pageNumber);
            document.finishPage(page);
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(w, h, pageNumber).create());
            canvas = page.getCanvas();
            nextY = quote ? drawDesignedHeader(canvas, paint, size, docTitle, bannerColor) : m + 12;
        }
        android.graphics.RectF tafRect = new android.graphics.RectF(m, nextY, w - m, nextY + tafH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#F8FAFC"));
        canvas.drawRoundRect(tafRect, 3f * s, 3f * s, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.6f);
        paint.setColor(Color.parseColor("#CBD5E1"));
        canvas.drawRoundRect(tafRect, 3f * s, 3f * s, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#334155"));
        paint.setFakeBoldText(false);
        paint.setTextSize(8.2f * s);
        paint.setTextAlign(startAlign);
        String tafText = context.getString(R.string.pdf_amount_in_words_colon) + " " + Tafqeet.toWords(context, Math.abs(header.netAmount));
        canvas.drawText(trimToWidth(paint, tafText, usable - 16f * s), rtl ? (w - m - 8f * s) : (m + 8f * s), nextY + tafH * 0.67f, paint);

        // خانات التوقيع الثلاث المؤطّرة
        int sigY = nextY + Math.round(tafH + 14f * s);
        if(quote){
            String terms=context.getString(R.string.q98_until)+"  "+new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date(header.dueDate));
            if(header.notes!=null && !header.notes.trim().isEmpty())
                terms+="\n"+context.getString(R.string.q98_terms)+"  "+header.notes.trim();
            android.text.TextPaint text=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            text.setTypeface(AppFontHelper.getAppTypeface(context,false));
            text.setColor(bannerColor);
            text.setTextSize(12*s);
            android.text.StaticLayout block=android.text.StaticLayout.Builder.obtain(terms,0,terms.length(),text,usable)
                    .setTextDirection(rtl?android.text.TextDirectionHeuristics.RTL:android.text.TextDirectionHeuristics.LTR)
                    .setLineSpacing(2*s,1).build();
            for(int line=0;line<block.getLineCount();line++){
                int height=block.getLineBottom(line)-block.getLineTop(line);
                if(sigY+height>h-m-30*s){
                    drawDocumentFooter(canvas,paint,size,pageNumber);
                    document.finishPage(page);
                    page=document.startPage(new PdfDocument.PageInfo.Builder(w,h,++pageNumber).create());
                    canvas=page.getCanvas();
                    sigY=drawDesignedHeader(canvas,paint,size,docTitle,bannerColor);
                }
                canvas.save();
                canvas.clipRect(m,sigY,w-m,sigY+height);
                canvas.translate(m,sigY-block.getLineTop(line));
                block.draw(canvas);
                canvas.restore();
                sigY+=height;
            }
            sigY+=10;
        }
        if (sigY + 50f * s < h - m - 26f * s) {
            drawSignatureBoxes(canvas, paint, size, sigY);
        }

        drawDocumentFooter(canvas, paint, size, pageNumber);
        document.finishPage(page);
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            String safeNum = invNumber.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]", "_");
            File file = new File(dir, (quote?"Quote_":"Invoice_") + safeNum + "_" + size.name() + "_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                document.writeTo(fos);
            }
            document.close();
            showToastOnMain(context.getString(R.string.msg_report_saved, file.getName()), Toast.LENGTH_LONG);
            return file;
        } catch (Exception e) {
            try { document.close(); } catch (Exception ignored) {}
            showToastOnMain(context.getString(R.string.err_save_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }

    public File createVoucherPdfFile(Voucher voucher,
                                     @Nullable String partnerName,
                                     @Nullable String accountName,
                                     @Nullable String boxName,
                                     @Nullable User user) {
        return createVoucherPdfFile(voucher, partnerName, accountName, boxName, user, PaperSize.A4);
    }

    public File createVoucherPdfFile(Voucher voucher,
                                     @Nullable String partnerName,
                                     @Nullable String accountName,
                                     @Nullable String boxName,
                                     @Nullable User user,
                                     PaperSize paperSize) {
        if (voucher == null) return null;
        PaperSize size = (paperSize != null) ? paperSize : PaperSize.A4;
        boolean rtl = isRtl();
        boolean isReceipt = "RECEIPT".equalsIgnoreCase(voucher.type);
        int w = size.width;
        int h = size.height;
        int m = size.margin;
        float s = size.scale;
        int usable = w - m * 2;
        Paint.Align startAlign = rtl ? Paint.Align.RIGHT : Paint.Align.LEFT;
        Paint.Align endAlign = rtl ? Paint.Align.LEFT : Paint.Align.RIGHT;
        int startX = rtl ? (w - m) : m;
        int endX = rtl ? m : (w - m);

        int bannerColor = isReceipt ? Color.parseColor("#006C50") : Color.parseColor("#9A3412");
        String title = context.getString(isReceipt ? R.string.pdf_receipt_voucher_title : R.string.pdf_payment_voucher_title);

        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(w, h, 1).create());
        Canvas canvas = page.getCanvas();
        int y = drawDesignedHeader(canvas, paint, size, title, bannerColor);

        String vNum = voucher.voucherNumber != null ? voucher.voucherNumber : "-";
        long vDate = voucher.date != null ? voucher.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(vDate));
        String sym = (voucher.currencySymbol != null && !voucher.currencySymbol.trim().isEmpty())
                ? (" " + voucher.currencySymbol.trim()) : "";
        double shownAmt = voucher.currencyAmount > 0.0 ? voucher.currencyAmount : voucher.amount;
        String counterpart = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((accountName != null && !accountName.trim().isEmpty()) ? accountName.trim() : "-");

        // شريط البيانات العلوية (رقم السند / التاريخ / الصندوق)
        paint.setColor(Color.parseColor("#111827"));
        paint.setTextSize(9.5f * s);
        paint.setFakeBoldText(true);
        paint.setTextAlign(startAlign);
        canvas.drawText(context.getString(R.string.label_voucher_number_colon) + " " + vNum, startX, y + 12f * s, paint);
        paint.setFakeBoldText(false);
        paint.setTextAlign(endAlign);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, endX, y + 12f * s, paint);
        y += Math.round(24f * s);

        // مربع المبلغ المركزي البارز
        float amtH = 44f * s;
        android.graphics.RectF amtRect = new android.graphics.RectF(m + usable * 0.14f, y, w - m - usable * 0.14f, y + amtH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isReceipt ? Color.parseColor("#ECFDF5") : Color.parseColor("#FFF7ED"));
        canvas.drawRoundRect(amtRect, 6f * s, 6f * s, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.3f);
        paint.setColor(bannerColor);
        canvas.drawRoundRect(amtRect, 6f * s, 6f * s, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(bannerColor);
        paint.setFakeBoldText(true);
        paint.setTextSize(17.5f * s);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(UIHelper.formatSmartAmount(shownAmt) + sym, w / 2f, y + amtH * 0.66f, paint);
        y += Math.round(amtH + 18f * s);

        // أسطر السند الرسمية بفواصل خفيفة
        String partyLabel = context.getString(isReceipt ? R.string.pdf_receipt_from_colon : R.string.pdf_paid_to_colon);
        String[][] rows = new String[][] {
                { partyLabel, counterpart },
                { context.getString(R.string.pdf_amount_in_words_colon), Tafqeet.toWords(context, Math.abs(voucher.amount)) },
                { context.getString(R.string.pdf_for_purpose_colon), (voucher.description != null && !voucher.description.trim().isEmpty()) ? voucher.description.trim() : "-" },
                { context.getString(R.string.pdf_payment_method_colon), (boxName != null && !boxName.trim().isEmpty()) ? boxName.trim() : "-" },
                { context.getString(R.string.label_user_colon), (user != null && user.fullName != null) ? user.fullName : "-" }
        };

        float rowStep = 26f * s;
        for (String[] r : rows) {
            paint.setFakeBoldText(true);
            paint.setColor(Color.parseColor("#374151"));
            paint.setTextSize(9.5f * s);
            paint.setTextAlign(startAlign);
            canvas.drawText(r[0], startX, y, paint);

            paint.setFakeBoldText(false);
            paint.setColor(Color.parseColor("#111827"));
            float valX = rtl ? (startX - 92f * s) : (startX + 92f * s);
            canvas.drawText(trimToWidth(paint, r[1], usable - 96f * s), valX, y, paint);

            paint.setStrokeWidth(0.6f);
            paint.setColor(Color.parseColor("#E2E8F0"));
            canvas.drawLine(m, y + 8f * s, w - m, y + 8f * s, paint);
            y += Math.round(rowStep);
        }

        // خانات التوقيع الثلاث
        int sigY = y + Math.round(16f * s);
        if (sigY + 50f * s < h - m - 26f * s) {
            drawSignatureBoxes(canvas, paint, size, sigY);
        }

        drawDocumentFooter(canvas, paint, size, 1);
        document.finishPage(page);
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            String safeNum = vNum.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]", "_");
            File file = new File(dir, "Voucher_" + safeNum + "_" + size.name() + "_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                document.writeTo(fos);
            }
            document.close();
            showToastOnMain(context.getString(R.string.msg_report_saved, file.getName()), Toast.LENGTH_LONG);
            return file;
        } catch (Exception e) {
            try { document.close(); } catch (Exception ignored) {}
            showToastOnMain(context.getString(R.string.err_save_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }


    public static boolean isNewDesignEnabled(Context c){
        return true; // التصميم الجديد إلزامي للتقارير التنفيذية (أُلغي التبديل الانتقالي)
    }

    public File createExecutiveFinancialPdf(com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.FinancialReportPayload p,
                                            long from, long to, PaperSize size){
        if (isNewDesignEnabled(context)) return PdfReportDesign.renderFinancial(context, p, from, to, size);
        return createReportPdfFile(p.title, p.exportHeaders, p.exportRows, size);
    }

    public File createExecutiveStatementPdf(com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload p,
                                            long from, long to, PaperSize size){
        if (isNewDesignEnabled(context)) return PdfReportDesign.renderStatement(context, p, from, to, size);
        java.util.List<TransactionRow> rows = new java.util.ArrayList<>();
        for (com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementEntry e : p.entries){
            TransactionRow r = new TransactionRow();
            r.date = e.timestampMs; r.refNumber = e.docNumber; r.description = e.description;
            r.debit = e.debit; r.credit = e.credit; r.balance = e.runningBalance; r.type = e.type.name();
            rows.add(r);
        }
        String period = com.hpp.accountantpro.ui.reports.executive.ExecutiveDateRangeHelper.formatRange(from, to);
        return createStatementPdf(p.accountName, p.accountCode, period, rows, p.totalDebit, p.totalCredit,
                p.isDebitBalance ? p.currentBalance : -p.currentBalance);
    }
}
