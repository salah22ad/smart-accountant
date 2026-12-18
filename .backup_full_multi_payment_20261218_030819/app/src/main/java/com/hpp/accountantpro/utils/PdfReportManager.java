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
        PdfDocument document = new PdfDocument();
        // صفحة A4
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));

        int y = MARGIN;

        // 1. الترويسة (اسم المؤسسة)
        y = drawHeader(canvas, paint, y, context.getString(R.string.pdf_sales_tax_invoice));

        // 2. بيانات الفاتورة (رقم، تاريخ، عميل)
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(12);
        canvas.drawText(context.getString(R.string.label_invoice_number_colon) + " " + header.invoiceNumber, PAGE_WIDTH - MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(header.date)), PAGE_WIDTH - MARGIN, y + 20, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        String clientName = (header.partnerId != null) ? context.getString(R.string.registered_customer) : context.getString(R.string.cash_customer); // يفضل جلب الاسم الحقيقي
        canvas.drawText(context.getString(R.string.label_customer_colon) + " " + clientName, MARGIN, y, paint);
        canvas.drawText(context.getString(R.string.label_user_colon) + " " + (user != null ? user.fullName : "-"), MARGIN, y + 20, paint);

        y += 50;

        // 3. جدول الأصناف
        int col1 = PAGE_WIDTH - MARGIN;       // الصنف
        int col2 = PAGE_WIDTH / 2;            // الكمية
        int col3 = PAGE_WIDTH / 2 - 80;       // السعر
        int col4 = MARGIN + 20;               // الإجمالي

        // العناوين
        paint.setColor(Color.LTGRAY);
        canvas.drawRect(MARGIN, y - 15, PAGE_WIDTH - MARGIN, y + 5, paint);
        paint.setColor(Color.BLACK);
        paint.setFakeBoldText(true);

        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(context.getString(R.string.col_item), col1, y, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(context.getString(R.string.quantity), col2, y, paint);
        canvas.drawText(context.getString(R.string.price), col3, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(context.getString(R.string.total), col4, y, paint);

        y += 25;
        paint.setFakeBoldText(false);

        // التكرار على الأصناف
        for (InvoiceDetailItem item : details) {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(item.productName, col1, y, paint);

            paint.setTextAlign(Paint.Align.CENTER);
            String qtyWithUnit = UnitConversionHelper.formatQty(item.quantity)
                    + (item.unitName != null && !item.unitName.trim().isEmpty() ? (" " + item.unitName.trim()) : "");
            canvas.drawText(qtyWithUnit, col2, y, paint);
            canvas.drawText(UIHelper.formatSmartAmount(item.price), col3, y, paint);

            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(UIHelper.formatSmartAmount(item.total), col4, y, paint);

            y += 20;
        }

        y += 20;
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 30;

        // 4. الإجماليات
        paint.setTextSize(14);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.LEFT);

        canvas.drawText(context.getString(R.string.label_total_colon) + " " + UIHelper.formatSmartAmount(header.totalAmount), MARGIN, y, paint);
        y += 20;
        canvas.drawText(context.getString(R.string.label_discount_colon) + " " + UIHelper.formatSmartAmount(header.discountAmount), MARGIN, y, paint); // تأكد من الاسم في Header
        y += 20;
        paint.setTextSize(16);
        paint.setColor(Color.RED);
        canvas.drawText(context.getString(R.string.label_net_colon) + " " + UIHelper.formatSmartAmount(header.netAmount), MARGIN, y, paint);

        // 5. التذييل
        drawFooter(canvas, paint);

        document.finishPage(page);
        savePdf(document, "Invoice_" + header.invoiceNumber);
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
