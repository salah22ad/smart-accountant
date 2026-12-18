package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.R;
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

    private final Context context;
    private final PrefsManager prefs;
    
    // أبعاد A4 القياسية (72 DPI)
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 40;

    public PdfReportManager(Context context) {
        this.context = context;
        this.prefs = new PrefsManager(context);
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
        boolean showName = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_NAME, true);
        boolean showPhone = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_PHONE, true);

        // الشعار (يسار الصفحة)
        String logoPath = prefs.getString(PrefsManager.KEY_LOGO_PATH);
        if (!logoPath.isEmpty()) {
            Bitmap logo = BitmapFactory.decodeFile(logoPath);
            if (logo != null) {
                Bitmap scaled = Bitmap.createScaledBitmap(logo, 80, 80, false);
                canvas.drawBitmap(scaled, MARGIN, y, paint);
            }
        }

        // نصوص الترويسة (وسط الصفحة)
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Color.BLACK);
        
        if (showName) {
            paint.setTextSize(18);
            paint.setFakeBoldText(true);
            canvas.drawText(prefs.getString(PrefsManager.KEY_SHOP_NAME_AR), PAGE_WIDTH / 2, y + 30, paint);
        }
        
        if (showPhone) {
            paint.setTextSize(12);
            paint.setFakeBoldText(false);
            canvas.drawText(prefs.getString(PrefsManager.KEY_MOBILE), PAGE_WIDTH / 2, y + 50, paint);
        }

        // عنوان التقرير (تحت الترويسة)
        y += 100;
        paint.setColor(Color.parseColor("#006C50")); // لون مميز
        paint.setTextSize(22);
        paint.setFakeBoldText(true);
        canvas.drawText(title, PAGE_WIDTH / 2, y, paint);
        
        paint.setColor(Color.GRAY);
        paint.setTextSize(10);
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + new java.text.SimpleDateFormat("yyyy-MM-dd").format(new Date()), PAGE_WIDTH - MARGIN - 120, y, paint);

        paint.setStrokeWidth(1);
        canvas.drawLine(MARGIN, y + 20, PAGE_WIDTH - MARGIN, y + 20, paint);
        
        return y + 50;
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
        if (prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_ADDRESS, true)) {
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
        String docTitle;
        if (InvoiceType.PURCHASE.name().equals(invType)) {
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
        canvas.drawText(context.getString(R.string.label_invoice_number_colon) + " " + invNumber, PAGE_WIDTH - MARGIN, y, paint);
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
        canvas.drawText(context.getString(R.string.label_paid_colon) + " " + UIHelper.formatSmartAmount(header.paidAmount), MARGIN, y, paint);
        y += 18;
        if (header.remainingAmount > 0.009) {
            paint.setColor(Color.parseColor("#DC2626"));
            canvas.drawText(context.getString(R.string.label_remaining_colon) + " " + UIHelper.formatSmartAmount(header.remainingAmount), MARGIN, y, paint);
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
        drawFooter(canvas, paint);
        paint.setColor(Color.GRAY);
        paint.setTextSize(9);
        paint.setFakeBoldText(false);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.page_number_label, pageNumber), PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 25, paint);
    }


    public File createReportPdfFile(String reportTitle, String[] headers, List<ReportsDao.ReportRow> data) {
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        int pageNumber = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, reportTitle);
        y = drawReportHeaders(canvas, paint, y, headers);

        int col1X = PAGE_WIDTH - MARGIN;
        int col2X = PAGE_WIDTH / 2;
        int col3X = MARGIN + 20;

        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(false);

        for (ReportsDao.ReportRow row : data) {
            if (y > PAGE_HEIGHT - 95) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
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

}
