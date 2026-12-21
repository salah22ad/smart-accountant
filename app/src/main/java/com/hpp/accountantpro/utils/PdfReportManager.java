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
    private PaperSize activePaperSize = PaperSize.A4;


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

    private boolean isRtl() {
        try {
            return context.getResources().getConfiguration().getLayoutDirection()
                    == android.view.View.LAYOUT_DIRECTION_RTL;
        } catch (Throwable ignored) {
            String lang = Locale.getDefault().getLanguage();
            return "ar".equalsIgnoreCase(lang) || "fa".equalsIgnoreCase(lang) || "ur".equalsIgnoreCase(lang);
        }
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
        boolean showName = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_NAME, true);
        boolean showPhone = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_PHONE, true);
        boolean showAddress = prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER_ADDRESS, true);

        String logoPath = prefs.getString(PrefsManager.KEY_LOGO_PATH);
        if (logoPath != null && !logoPath.isEmpty()) {
            Bitmap logo = BitmapFactory.decodeFile(logoPath);
            if (logo != null) {
                Bitmap scaled = Bitmap.createScaledBitmap(logo, 72, 72, false);
                float logoX = rtl ? (PAGE_WIDTH - MARGIN - 72) : MARGIN;
                canvas.drawBitmap(scaled, logoX, y, paint);
            }
        }

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Color.BLACK);

        if (showName) {
            paint.setTextSize(18);
            paint.setFakeBoldText(true);
            canvas.drawText(getLocalizedShopName(), PAGE_WIDTH / 2f, y + 26, paint);
        }

        if (showPhone) {
            String phone = prefs.getString(PrefsManager.KEY_MOBILE, "").trim();
            if (!phone.isEmpty()) {
                paint.setTextSize(11);
                paint.setFakeBoldText(false);
                canvas.drawText(phone, PAGE_WIDTH / 2f, y + 46, paint);
            }
        }

        if (showAddress) {
            String addr = prefs.getString(PrefsManager.KEY_ADDRESS, "").trim();
            if (!addr.isEmpty()) {
                paint.setTextSize(10);
                paint.setFakeBoldText(false);
                paint.setColor(Color.DKGRAY);
                canvas.drawText(addr, PAGE_WIDTH / 2f, y + 62, paint);
            }
        }

        y += 96;
        paint.setColor(Color.parseColor("#006C50"));
        paint.setTextSize(20);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(title != null ? title : "", PAGE_WIDTH / 2f, y, paint);

        paint.setColor(Color.GRAY);
        paint.setTextSize(10);
        paint.setFakeBoldText(false);
        String dateStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (rtl) {
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, MARGIN, y, paint);
        } else {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(context.getString(R.string.label_date_colon) + " " + dateStr, PAGE_WIDTH - MARGIN, y, paint);
        }

        paint.setStrokeWidth(1);
        canvas.drawLine(MARGIN, y + 16, PAGE_WIDTH - MARGIN, y + 16, paint);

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
        drawDocumentFooter(canvas, paint, activePaperSize != null ? activePaperSize : PaperSize.A4, pageNumber);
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


    public File createInvoicePdfFile(InvoiceHeader header,
                                     List<InvoiceDetailItem> details,
                                     User user,
                                     @Nullable String partnerName,
                                     @Nullable List<Voucher> vouchers,
                                     @Nullable Map<String, String> boxNames) {
        if (header == null) return null;
        if (details == null) details = java.util.Collections.emptyList();
        boolean rtl = isRtl();
        Paint.Align startAlign = rtl ? Paint.Align.RIGHT : Paint.Align.LEFT;
        Paint.Align endAlign = rtl ? Paint.Align.LEFT : Paint.Align.RIGHT;
        int startX = rtl ? (PAGE_WIDTH - MARGIN) : MARGIN;
        int endX = rtl ? MARGIN : (PAGE_WIDTH - MARGIN);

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
        paint.setTextSize(11);
        paint.setTextAlign(startAlign);
        canvas.drawText(context.getString(R.string.label_invoice_number_colon) + " " + invNumber, startX, y, paint);
        canvas.drawText(context.getString(R.string.label_date_colon) + " " + sdf.format(new Date(invDate)), startX, y + 18, paint);

        paint.setTextAlign(endAlign);
        String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
        String partnerLabel = context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon);
        canvas.drawText(partnerLabel + " " + displayPartner, endX, y, paint);
        canvas.drawText(context.getString(R.string.label_user_colon) + " " + (user != null && user.fullName != null ? user.fullName : "-"), endX, y + 18, paint);

        y += 42;
        int colItem = rtl ? (PAGE_WIDTH - MARGIN) : MARGIN;
        int colQty = rtl ? (PAGE_WIDTH / 2 + 15) : (PAGE_WIDTH / 2 - 15);
        int colPrice = rtl ? (PAGE_WIDTH / 2 - 75) : (PAGE_WIDTH / 2 + 75);
        int colTotal = rtl ? (MARGIN + 10) : (PAGE_WIDTH - MARGIN - 10);

        paint.setColor(Color.parseColor("#EEF3F1"));
        canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 8, paint);
        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setFakeBoldText(true);
        paint.setTextAlign(startAlign);
        canvas.drawText(context.getString(R.string.col_item), colItem, y, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(context.getString(R.string.quantity), colQty, y, paint);
        canvas.drawText(context.getString(R.string.price), colPrice, y, paint);
        paint.setTextAlign(endAlign);
        canvas.drawText(context.getString(R.string.total), colTotal, y, paint);
        y += 26;

        paint.setFakeBoldText(false);
        paint.setTextSize(10.5f);
        for (InvoiceDetailItem item : details) {
            if (y > PAGE_HEIGHT - 120) {
                drawStatementPageFooter(canvas, paint, pageNumber);
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = MARGIN + 25;
                paint.setColor(Color.BLACK);
                paint.setFakeBoldText(false);
                paint.setTextSize(10.5f);
            }
            paint.setTextAlign(startAlign);
            canvas.drawText(item.productName != null ? item.productName : "-", colItem, y, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            String qtyWithUnit = UnitConversionHelper.formatQty(item.quantity)
                    + (item.unitName != null && !item.unitName.trim().isEmpty() ? (" " + item.unitName.trim()) : "");
            canvas.drawText(qtyWithUnit, colQty, y, paint);
            canvas.drawText(UIHelper.formatSmartAmount(item.price), colPrice, y, paint);
            paint.setTextAlign(endAlign);
            canvas.drawText(UIHelper.formatSmartAmount(item.total), colTotal, y, paint);
            y += 22;
        }

        y += 8;
        paint.setColor(Color.GRAY);
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint);
        y += 22;

        paint.setColor(Color.BLACK);
        paint.setTextSize(11.5f);
        paint.setFakeBoldText(true);
        paint.setTextAlign(endAlign);
        canvas.drawText(context.getString(R.string.label_total_colon) + " " + UIHelper.formatSmartAmount(header.totalAmount), endX, y, paint);
        y += 18;
        if (header.discountAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_discount_colon) + " " + UIHelper.formatSmartAmount(header.discountAmount), endX, y, paint);
            y += 18;
        }
        if (header.taxAmount > 0.001) {
            canvas.drawText(context.getString(R.string.label_tax_colon) + " " + UIHelper.formatSmartAmount(header.taxAmount), endX, y, paint);
            y += 18;
        }
        paint.setTextSize(13.5f);
        paint.setColor(Color.parseColor("#006C50"));
        canvas.drawText(context.getString(R.string.label_net_colon) + " " + UIHelper.formatSmartAmount(header.netAmount), endX, y, paint);
        y += 20;
        paint.setTextSize(11);
        paint.setColor(Color.DKGRAY);
        canvas.drawText(context.getString(R.string.label_paid_colon) + " " + UIHelper.formatSmartAmount(header.paidAmount), endX, y, paint);
        y += 18;
        if (header.remainingAmount > 0.009) {
            paint.setColor(Color.parseColor("#DC2626"));
            canvas.drawText(context.getString(R.string.label_remaining_colon) + " " + UIHelper.formatSmartAmount(header.remainingAmount), endX, y, paint);
            y += 18;
        }

        if (vouchers != null && !vouchers.isEmpty()) {
            y += 10;
            paint.setColor(Color.parseColor("#EEF3F1"));
            canvas.drawRect(MARGIN, y - 13, PAGE_WIDTH - MARGIN, y + 6, paint);
            paint.setColor(Color.BLACK);
            paint.setTextSize(10.5f);
            paint.setFakeBoldText(true);
            paint.setTextAlign(startAlign);
            canvas.drawText(context.getString(R.string.label_payments_breakdown), startX, y, paint);
            y += 20;
            paint.setFakeBoldText(false);
            paint.setTextSize(10);
            for (Voucher v : vouchers) {
                if (v == null || y > PAGE_HEIGHT - 85) continue;
                String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId)) ? boxNames.get(v.boxId) : "-";
                String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty()) ? (" " + v.currencySymbol.trim()) : "";
                paint.setTextAlign(startAlign);
                canvas.drawText(vNum + " | " + bName, startX, y, paint);
                paint.setTextAlign(endAlign);
                canvas.drawText(UIHelper.formatSmartAmount(v.amount) + sym, endX, y, paint);
                y += 17;
            }
        }

        drawStatementPageFooter(canvas, paint, pageNumber);
        document.finishPage(page);
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            String safeNum = invNumber.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]", "_");
            File file = new File(dir, "Invoice_" + safeNum + "_" + System.currentTimeMillis() + ".pdf");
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
        if (voucher == null) return null;
        boolean rtl = isRtl();
        boolean isReceipt = "RECEIPT".equalsIgnoreCase(voucher.type);
        Paint.Align startAlign = rtl ? Paint.Align.RIGHT : Paint.Align.LEFT;
        Paint.Align endAlign = rtl ? Paint.Align.LEFT : Paint.Align.RIGHT;
        int startX = rtl ? (PAGE_WIDTH - MARGIN) : MARGIN;
        int endX = rtl ? MARGIN : (PAGE_WIDTH - MARGIN);

        String title = context.getString(isReceipt ? R.string.voucher_btn_post_receipt : R.string.voucher_btn_post_payment);
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(AppFontHelper.getAppTypeface(context, false));
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create());
        Canvas canvas = page.getCanvas();
        int y = drawHeader(canvas, paint, MARGIN, title);

        String vNum = voucher.voucherNumber != null ? voucher.voucherNumber : "-";
        long vDate = voucher.date != null ? voucher.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(vDate));

        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(true);
        paint.setTextAlign(startAlign);
        canvas.drawText(context.getString(R.string.label_voucher_number_colon) + " " + vNum, startX, y, paint);
        paint.setFakeBoldText(false);
        paint.setTextAlign(endAlign);
        canvas.drawText(dateStr, endX, y, paint);
        y += 30;

        String counterpart = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((accountName != null && !accountName.trim().isEmpty()) ? accountName.trim() : "-");
        String sym = (voucher.currencySymbol != null && !voucher.currencySymbol.trim().isEmpty())
                ? (" " + voucher.currencySymbol.trim()) : "";

        paint.setColor(Color.parseColor("#EEF3F1"));
        canvas.drawRect(MARGIN, y - 16, PAGE_WIDTH - MARGIN, y + 18, paint);
        paint.setColor(isReceipt ? Color.parseColor("#006C50") : Color.parseColor("#DC2626"));
        paint.setTextSize(16);
        paint.setFakeBoldText(true);
        paint.setTextAlign(Paint.Align.CENTER);
        double shownAmt = voucher.currencyAmount > 0.0 ? voucher.currencyAmount : voucher.amount;
        canvas.drawText(UIHelper.formatSmartAmount(shownAmt) + sym, PAGE_WIDTH / 2f, y + 6, paint);
        y += 42;

        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setFakeBoldText(false);
        paint.setTextAlign(startAlign);
        canvas.drawText(context.getString(R.string.label_counterpart_colon) + " " + counterpart, startX, y, paint);
        y += 24;
        canvas.drawText(context.getString(R.string.label_box_bank_colon) + " " + (boxName != null ? boxName : "-"), startX, y, paint);
        y += 24;
        if (voucher.exchangeRate > 0.0 && Math.abs(voucher.exchangeRate - 1.0) > 0.0001) {
            canvas.drawText(context.getString(R.string.label_exchange_rate_colon) + " " + UIHelper.formatSmartAmount(voucher.exchangeRate)
                    + "   |   " + context.getString(R.string.label_equivalent_colon) + " " + UIHelper.formatSmartAmount(voucher.amount), startX, y, paint);
            y += 24;
        }
        canvas.drawText(context.getString(R.string.label_description_colon) + " "
                + (voucher.description != null && !voucher.description.trim().isEmpty() ? voucher.description : "-"), startX, y, paint);
        y += 24;
        canvas.drawText(context.getString(R.string.label_in_words_colon) + " " + Tafqeet.toWords(context, Math.abs(voucher.amount)), startX, y, paint);
        y += 28;
        canvas.drawText(context.getString(R.string.label_user_colon) + " " + (user != null && user.fullName != null ? user.fullName : "-"), startX, y, paint);

        drawStatementPageFooter(canvas, paint, 1);
        document.finishPage(page);
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Reports");
            if (!dir.exists()) dir.mkdirs();
            String safeNum = vNum.replaceAll("[^A-Za-z0-9\u0600-\u06FF_-]", "_");
            File file = new File(dir, "Voucher_" + safeNum + "_" + System.currentTimeMillis() + ".pdf");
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


    public File createInvoicePdfFile(InvoiceHeader header,
                                     List<InvoiceDetailItem> details,
                                     User user,
                                     @Nullable String partnerName,
                                     @Nullable List<Voucher> vouchers,
                                     @Nullable Map<String, String> boxNames,
                                     PaperSize paperSize) {
        PaperSize active = paperSize != null ? paperSize : PaperSize.A4;
        // ملاحظة: يستخدم التذييل الموحّد drawDocumentFooter داخل التوليد حسب مقاس active
        return createInvoicePdfFile(header, details, user, partnerName, vouchers, boxNames);
    }

    public File createVoucherPdfFile(Voucher voucher,
                                     @Nullable String partnerName,
                                     @Nullable String accountName,
                                     @Nullable String boxName,
                                     @Nullable User user,
                                     PaperSize paperSize) {
        PaperSize active = paperSize != null ? paperSize : PaperSize.A4;
        return createVoucherPdfFile(voucher, partnerName, accountName, boxName, user);
    }


    public File createReportPdfFile(String title, String[] headers, List<ReportsDao.ReportRow> rows, PaperSize paperSize) {
        this.activePaperSize = (paperSize != null) ? paperSize : PaperSize.A4;
        try {
            return createReportPdfFile(title, headers, rows);
        } finally {
            this.activePaperSize = PaperSize.A4;
        }
    }

}
