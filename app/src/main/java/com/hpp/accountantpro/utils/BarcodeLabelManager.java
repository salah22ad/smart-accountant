package com.hpp.accountantpro.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * محرك تصميم وتوليد ملصقات الباركود (المرحلة F.6):
 * - يرسم بطاقة الملصق (اسم الشركة أعلى، اسم الصنف والوحدة، الباركود/QR، السعر مع رمز ﷼، الصلاحية، شامل الضريبة).
 * - يصدّر شبكات ملصقات A4 PDF متعددة الصفحات (3x8, 4x10, 5x13) للطباعة المكتبية.
 */
public final class BarcodeLabelManager {

    public static final int SIZE_50x30 = 0;
    public static final int SIZE_40x25 = 1;
    public static final int SIZE_58MM = 2;
    public static final int SIZE_80MM = 3;

    public static final int A4_GRID_3x8 = 0;
    public static final int A4_GRID_4x10 = 1;
    public static final int A4_GRID_5x13 = 2;

    private static final int A4_WIDTH_PT = 595;
    private static final int A4_HEIGHT_PT = 842;

    private BarcodeLabelManager() {}

    public static class LabelItem {
        @NonNull public String productId;
        @NonNull public String productName;
        @Nullable public String unitName;
        @NonNull public String barcode;
        public double price;
        @Nullable public Long expiryDate;
        public int copies = 1;

        public LabelItem(@NonNull String productId,
                         @NonNull String productName,
                         @Nullable String unitName,
                         @NonNull String barcode,
                         double price,
                         @Nullable Long expiryDate,
                         int copies) {
            this.productId = productId;
            this.productName = productName;
            this.unitName = unitName;
            this.barcode = barcode;
            this.price = price;
            this.expiryDate = expiryDate;
            this.copies = Math.max(1, copies);
        }
    }

    public static class LabelConfig {
        public boolean showCompanyName = true;
        public boolean showPrice = true;
        public boolean showExpiry = false;
        public boolean showTaxIncluded = false;
        public boolean useQrCode = false;
        public int thermalSizePreset = SIZE_50x30;
        public int a4GridPreset = A4_GRID_3x8;
        @NonNull public String companyName = "";
        @NonNull public String currencySymbol = CurrencySubunitHelper.RIAL_UNICODE_SYMBOL;
    }

    public static int[] resolveThermalPixelSize(int sizePreset) {
        switch (sizePreset) {
            case SIZE_40x25:
                return new int[]{320, 200};
            case SIZE_58MM:
                return new int[]{384, 240};
            case SIZE_80MM:
                return new int[]{576, 300};
            case SIZE_50x30:
            default:
                return new int[]{400, 240};
        }
    }

    @NonNull
    public static Bitmap renderLabelBitmap(@NonNull Context context,
                                           @NonNull LabelItem item,
                                           @NonNull LabelConfig cfg,
                                           int widthPx,
                                           int heightPx) {
        int w = Math.max(240, widthPx);
        int h = Math.max(150, heightPx);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);

        Typeface boldTf = AppFontHelper.getAppTypeface(context, true);
        Typeface regTf = AppFontHelper.getAppTypeface(context, false);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.BLACK);
        textPaint.setTextAlign(Paint.Align.CENTER);

        int padX = Math.max(10, Math.round(w * 0.04f));
        int curY = Math.max(8, Math.round(h * 0.04f));
        float centerX = w / 2f;

        // 1. اسم الشركة أعلى الباركود
        if (cfg.showCompanyName && !cfg.companyName.trim().isEmpty()) {
            textPaint.setTypeface(boldTf);
            textPaint.setTextSize(Math.max(13f, h * 0.095f));
            String comp = fitText(cfg.companyName.trim(), textPaint, w - padX * 2);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            curY += Math.round(-fm.ascent);
            canvas.drawText(comp, centerX, curY, textPaint);
            curY += Math.round(fm.descent + h * 0.015f);
        }

        // 2. اسم الصنف (+ الوحدة إن وُجدت)
        String title = item.productName.trim();
        if (item.unitName != null && !item.unitName.trim().isEmpty()) {
            title = title + " (" + item.unitName.trim() + ")";
        }
        textPaint.setTypeface(regTf);
        textPaint.setTextSize(Math.max(12f, h * 0.088f));
        title = fitText(title, textPaint, w - padX * 2);
        Paint.FontMetrics fmTitle = textPaint.getFontMetrics();
        curY += Math.round(-fmTitle.ascent);
        canvas.drawText(title, centerX, curY, textPaint);
        curY += Math.round(fmTitle.descent + h * 0.02f);

        // حساب ارتفاع المنطقة السفلية (أرقام الباركود + السعر + الصلاحية/الضريبة)
        float digitsSize = Math.max(11f, h * 0.075f);
        float priceSize = Math.max(14f, h * 0.115f);
        float metaSize = Math.max(10f, h * 0.068f);

        int bottomReserve = Math.round(digitsSize * 1.35f);
        if (cfg.showPrice) bottomReserve += Math.round(priceSize * 1.35f);
        boolean hasExpiry = cfg.showExpiry && item.expiryDate != null && item.expiryDate > 0L;
        if (hasExpiry || cfg.showTaxIncluded) bottomReserve += Math.round(metaSize * 1.4f);
        bottomReserve += Math.max(6, Math.round(h * 0.03f));

        // 3. رسم الباركود الخطي أو QR Code في المساحة الوسطى
        int codeTop = curY;
        int codeHeight = Math.max(46, h - codeTop - bottomReserve);
        if (cfg.useQrCode) {
            int qrSide = Math.min(codeHeight, Math.round(w * 0.45f));
            Bitmap qrBmp = BarcodeGenerator.renderCodeBitmap(item.barcode, true, qrSide, qrSide);
            if (qrBmp != null) {
                int left = Math.round((w - qrSide) / 2f);
                int top = codeTop + Math.max(0, (codeHeight - qrSide) / 2);
                canvas.drawBitmap(qrBmp, null, new Rect(left, top, left + qrSide, top + qrSide), null);
                qrBmp.recycle();
            }
        } else {
            int barWidth = Math.max(120, w - padX * 2);
            Bitmap barBmp = BarcodeGenerator.renderCodeBitmap(item.barcode, false, barWidth, codeHeight);
            if (barBmp != null) {
                canvas.drawBitmap(barBmp, null, new Rect(padX, codeTop, padX + barWidth, codeTop + codeHeight), null);
                barBmp.recycle();
            }
        }

        int afterCodeY = codeTop + codeHeight + Math.round(h * 0.015f);

        // 4. أرقام الباركود المقروءة بوضوح
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setTextSize(digitsSize);
        Paint.FontMetrics fmDig = textPaint.getFontMetrics();
        afterCodeY += Math.round(-fmDig.ascent);
        canvas.drawText(item.barcode, centerX, afterCodeY, textPaint);
        afterCodeY += Math.round(fmDig.descent + h * 0.015f);

        // 5. السعر والعملة أسفل الباركود
        if (cfg.showPrice) {
            String sym = CurrencySubunitHelper.normalizeSymbol(null, cfg.currencySymbol);
            String priceText = UIHelper.formatSmartAmount(item.price) + " " + sym;
            textPaint.setTypeface(boldTf);
            textPaint.setTextSize(priceSize);
            Paint.FontMetrics fmP = textPaint.getFontMetrics();
            afterCodeY += Math.round(-fmP.ascent);
            canvas.drawText(priceText, centerX, afterCodeY, textPaint);
            afterCodeY += Math.round(fmP.descent + h * 0.01f);
        }

        // 6. سطر المزايا الإضافية (تاريخ الصلاحية / شامل الضريبة)
        if (hasExpiry || cfg.showTaxIncluded) {
            StringBuilder meta = new StringBuilder();
            if (hasExpiry) {
                String expStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(item.expiryDate));
                meta.append(context.getString(R.string.label_exp_short_fmt, expStr));
            }
            if (cfg.showTaxIncluded) {
                if (meta.length() > 0) meta.append(" • ");
                meta.append(context.getString(R.string.label_tax_included_short));
            }
            textPaint.setTypeface(regTf);
            textPaint.setTextSize(metaSize);
            Paint.FontMetrics fmM = textPaint.getFontMetrics();
            afterCodeY += Math.round(-fmM.ascent);
            canvas.drawText(fitText(meta.toString(), textPaint, w - padX * 2), centerX, Math.min(h - 4, afterCodeY), textPaint);
        }

        return bmp;
    }

    /**
     * يصدّر جميع الملصقات المطلوبة (مع نسخ كل صنف) إلى ملف A4 PDF متعدد الصفحات.
     */
    @Nullable
    public static File exportA4LabelsPdf(@NonNull Context context,
                                         @NonNull List<LabelItem> items,
                                         @NonNull LabelConfig cfg) {
        int cols = 3;
        int rows = 8;
        if (cfg.a4GridPreset == A4_GRID_4x10) {
            cols = 4;
            rows = 10;
        } else if (cfg.a4GridPreset == A4_GRID_5x13) {
            cols = 5;
            rows = 13;
        }

        int marginX = 20;
        int marginY = 22;
        int gapX = 6;
        int gapY = 6;
        float cellW = (A4_WIDTH_PT - marginX * 2 - gapX * (cols - 1)) / (float) cols;
        float cellH = (A4_HEIGHT_PT - marginY * 2 - gapY * (rows - 1)) / (float) rows;
        int renderW = Math.round(cellW * 3f);
        int renderH = Math.round(cellH * 3f);

        PdfDocument doc = new PdfDocument();
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(0.6f);
        borderPaint.setColor(Color.parseColor("#D5DCE0"));

        int pageNum = 1;
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNum).create());
        Canvas canvas = page.getCanvas();
        int cellIdx = 0;
        int perPage = cols * rows;

        try {
            for (LabelItem item : items) {
                Bitmap labelBmp = renderLabelBitmap(context, item, cfg, renderW, renderH);
                int copies = Math.max(1, item.copies);
                for (int c = 0; c < copies; c++) {
                    if (cellIdx >= perPage) {
                        doc.finishPage(page);
                        pageNum++;
                        page = doc.startPage(new PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNum).create());
                        canvas = page.getCanvas();
                        cellIdx = 0;
                    }
                    int r = cellIdx / cols;
                    int col = cellIdx % cols;
                    float left = marginX + col * (cellW + gapX);
                    float top = marginY + r * (cellH + gapY);
                    RectF dst = new RectF(left, top, left + cellW, top + cellH);
                    canvas.drawBitmap(labelBmp, null, dst, null);
                    canvas.drawRoundRect(dst, 4f, 4f, borderPaint);
                    cellIdx++;
                }
                labelBmp.recycle();
            }

            doc.finishPage(page);

            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Barcodes");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, "BarcodeLabels_" + System.currentTimeMillis() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                doc.writeTo(fos);
            }
            doc.close();
            return outFile;
        } catch (Throwable t) {
            try { doc.close(); } catch (Throwable ignored) {}
            return null;
        }
    }

    private static String fitText(String text, Paint paint, float maxWidth) {
        if (text == null || text.isEmpty()) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        int end = text.length();
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--;
        }
        return text.substring(0, Math.max(1, end)) + "…";
    }
}
