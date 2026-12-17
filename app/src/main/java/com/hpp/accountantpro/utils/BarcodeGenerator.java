package com.hpp.accountantpro.utils;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * محرك توليد ورسم الباركود (المرحلة F.6):
 * - يولّد باركود داخلي قياسي EAN-13 ببادئة GS1 الداخلية (20) ورقم تحقق صحيح 100%.
 * - يرسم باركود خطي (EAN-13 أو Code 128) أو QR Code بدقة عالية قابلة للمسح بأي قارئ ليزر أو كاميرا.
 */
public final class BarcodeGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private BarcodeGenerator() {}

    /**
     * يحسب رقم التحقق (Check Digit) القياسي لمعيار EAN-13 من أول 12 رقماً.
     */
    public static int computeEan13CheckDigit(@NonNull String twelveDigits) {
        String clean = NumericInputHelper.toAsciiDigits(twelveDigits).replaceAll("[^0-9]", "");
        if (clean.length() != 12) {
            throw new IllegalArgumentException("EAN-13 base must be exactly 12 digits");
        }
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int d = clean.charAt(i) - '0';
            sum += (i % 2 == 0) ? d : (d * 3);
        }
        return (10 - (sum % 10)) % 10;
    }

    public static boolean isValidEan13(@Nullable String code) {
        if (code == null) return false;
        String clean = NumericInputHelper.toAsciiDigits(code).trim();
        if (clean.length() != 13) return false;
        for (int i = 0; i < 13; i++) {
            char c = clean.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        int expected = computeEan13CheckDigit(clean.substring(0, 12));
        return (clean.charAt(12) - '0') == expected;
    }

    /**
     * يولّد باركود EAN-13 داخلي فريد يبدأ بالبادئة التجارية المخصصة للاستخدام الداخلي (20).
     */
    @NonNull
    public static String generateInternalEan13() {
        long timePart = Math.abs(System.currentTimeMillis() % 1000000L);
        int randPart = RANDOM.nextInt(10000);
        String body12 = String.format(Locale.US, "20%06d%04d", timePart, randPart);
        int check = computeEan13CheckDigit(body12);
        return body12 + check;
    }

    /**
     * يختار الصيغة المثلى تلقائياً: EAN-13 إذا كان الكود 13 رقماً صحيح التحقق، وإلا Code 128 لأي باركود تجاري أو نصي.
     */
    @NonNull
    public static BarcodeFormat resolve1DFormat(@NonNull String rawCode) {
        return isValidEan13(rawCode) ? BarcodeFormat.EAN_13 : BarcodeFormat.CODE_128;
    }

    @Nullable
    public static Bitmap renderCodeBitmap(@NonNull String content, boolean asQrCode, int widthPx, int heightPx) {
        String clean = NumericInputHelper.toAsciiDigits(content).trim();
        if (clean.isEmpty()) return null;
        try {
            BarcodeFormat format = asQrCode ? BarcodeFormat.QR_CODE : resolve1DFormat(clean);
            Map<EncodeHintType, Object> hints = new EnumMap<EncodeHintType.class>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, asQrCode ? 1 : 2);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

            BitMatrix matrix = new MultiFormatWriter().encode(clean, format, Math.max(80, widthPx), Math.max(40, heightPx), hints);
            int w = matrix.getWidth();
            int h = matrix.getHeight();
            int[] pixels = new int[w * h];
            for (int y = 0; y < h; y++) {
                int offset = y * w;
                for (int x = 0; x < w; x++) {
                    pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, w, 0, 0, w, h);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }
}
