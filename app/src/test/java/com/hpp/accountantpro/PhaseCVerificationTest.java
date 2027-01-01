package com.hpp.accountantpro;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.hpp.accountantpro.utils.DebtCollectionHelper;
import com.hpp.accountantpro.utils.ShiftClosingHelper;
import com.hpp.accountantpro.utils.StockAuditHelper;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

/**
 * اختبارات المحاكاة والتدقيق الآلي للمرحلة C (الرقابة والجرد وتحصيل الديون):
 * 1. مطابقة إغلاق الوردية (Z-Report): حساب الفارق، التصنيف (مطابق/عجز/زيادة)، وتنسيق التقرير AR/EN.
 * 2. جرد المخزون والصلاحية: فروق الكمية والقيمة، وتصنيف الأصناف المنتهية والقريبة من الانتهاء (30 يوماً).
 * 3. متابعة الديون وأعمار الذمم وتذكير واتساب: تصنيف الشرائح (0-30 / 31-60 / +60)، تطبيع الأرقام، وبناء رابط wa.me.
 * 4. التحقق المعماري من ربط المحرك المحاسبي (SHF/ADJ) وهوامش 20dp ومنع قص نصوص الأزرار في جميع شيتات المرحلة C.
 */
public class PhaseCVerificationTest {

    @Test
    public void shiftClosingHelper_computesVarianceClassifiesStatusAndFormatsZReport() {
        assertEquals(0.0, ShiftClosingHelper.calculateVariance(1500.0, 1500.0), 0.001);
        assertEquals(ShiftClosingHelper.STATUS_MATCHED, ShiftClosingHelper.classifyVariance(0.0));

        double shortage = ShiftClosingHelper.calculateVariance(1500.0, 1450.5);
        assertEquals(-49.5, shortage, 0.001);
        assertEquals(ShiftClosingHelper.STATUS_SHORTAGE, ShiftClosingHelper.classifyVariance(shortage));

        double surplus = ShiftClosingHelper.calculateVariance(1500.0, 1525.75);
        assertEquals(25.75, surplus, 0.001);
        assertEquals(ShiftClosingHelper.STATUS_SURPLUS, ShiftClosingHelper.classifyVariance(surplus));

        String reportAr = ShiftClosingHelper.buildZReportText(
                "متجر صافي", "أحمد", "الصندوق الرئيسي", "ر.س",
                1700000000000L, 1700028800000L,
                12, 4800.0, 4000.0, 800.0,
                1, 200.0, 1000.0, 500.0, 300.0,
                4000.0, 4025.75, 25.75, "زيادة في الصندوق", "SHF-2026-0001", "وردية صباحية", true);
        assertTrue(reportAr.contains("Z-Report"));
        assertTrue(reportAr.contains("SHF-2026-0001"));
        assertTrue(reportAr.contains("+25.75"));

        String reportEn = ShiftClosingHelper.buildZReportText(
                "Safi Store", "Ali", "Main Box", "SAR",
                1700000000000L, 1700028800000L,
                5, 1000.0, 1000.0, 0.0,
                0, 0.0, 0.0, 0.0, 0.0,
                1000.0, 1000.0, 0.0, "Matched Exactly", "SHF-2026-0002", "", false);
        assertTrue(reportEn.contains("Shift Closing Report"));
        assertTrue(reportEn.contains("SHF-2026-0002"));
    }

    @Test
    public void stockAuditHelper_computesVarianceAndClassifiesExpiryDates() {
        assertEquals(-3.0, StockAuditHelper.calculateVarianceQty(10.0, 7.0), 0.001);
        assertEquals(4.5, StockAuditHelper.calculateVarianceQty(10.0, 14.5), 0.001);
        assertEquals(-150.0, StockAuditHelper.calculateVarianceValue(-3.0, 50.0), 0.001);
        assertEquals(225.0, StockAuditHelper.calculateVarianceValue(4.5, 50.0), 0.001);

        long now = 1_750_000_000_000L;
        long day = StockAuditHelper.MILLIS_PER_DAY;

        assertEquals(StockAuditHelper.EXPIRY_NONE, StockAuditHelper.classifyExpiry(null, now, 30));
        assertEquals(StockAuditHelper.EXPIRY_NONE, StockAuditHelper.classifyExpiry(0L, now, 30));
        assertEquals(StockAuditHelper.EXPIRY_EXPIRED, StockAuditHelper.classifyExpiry(now - 2 * day, now, 30));
        assertEquals(StockAuditHelper.EXPIRY_SOON, StockAuditHelper.classifyExpiry(now + 10 * day, now, 30));
        assertEquals(StockAuditHelper.EXPIRY_OK, StockAuditHelper.classifyExpiry(now + 45 * day, now, 30));
        assertEquals(10, StockAuditHelper.daysUntilExpiry(now + 10 * day, now));
    }

    @Test
    public void debtCollectionHelper_classifiesAgingBucketsNormalizesPhonesAndBuildsWhatsAppUrl() {
        long now = 1_750_000_000_000L;
        long day = DebtCollectionHelper.MILLIS_PER_DAY;

        assertEquals(DebtCollectionHelper.BUCKET_0_30, DebtCollectionHelper.classifyAgingBucket(now - 15 * day, now));
        assertEquals(DebtCollectionHelper.BUCKET_31_60, DebtCollectionHelper.classifyAgingBucket(now - 45 * day, now));
        assertEquals(DebtCollectionHelper.BUCKET_61_PLUS, DebtCollectionHelper.classifyAgingBucket(now - 75 * day, now));

        assertEquals("967771234567", DebtCollectionHelper.normalizePhoneForWhatsApp("+967 771-234-567"));
        assertEquals("966501234567", DebtCollectionHelper.normalizePhoneForWhatsApp("00966 (50) 123 4567"));
        assertEquals("967771234567", DebtCollectionHelper.normalizePhoneForWhatsApp("٩٦٧٧٧١٢٣٤٥٦٧"));
        assertEquals("", DebtCollectionHelper.normalizePhoneForWhatsApp("1234"));

        String msgAr = DebtCollectionHelper.buildWhatsAppReminderMessage(
                "صافي برو", "محمد صالح", 1250.5, "ر.ي", "2026-12-01", true);
        assertTrue(msgAr.contains("محمد صالح"));
        assertTrue(msgAr.contains("1,250.50"));
        assertTrue(msgAr.contains("2026-12-01"));

        String url = DebtCollectionHelper.buildWhatsAppUrl("967771234567", msgAr);
        assertTrue(url.startsWith("https://wa.me/967771234567?text="));
    }

    @Test
    public void phaseCArchitecture_engineWiringSheetPaddingAndZeroButtonClipVerified() throws Exception {
        File javaRoot = resolveJavaRoot();
        File resRoot = resolveResRoot();

        String engineSrc = readFile(new File(javaRoot, "accounting/AccountingEngine.java"));
        assertTrue(engineSrc.contains("postShiftClosingSync("));
        assertTrue(engineSrc.contains("postStockAuditSync("));
        assertTrue(engineSrc.contains("return \"SHF\";"));
        assertTrue(engineSrc.contains("return \"ADJ\";"));
        assertTrue(engineSrc.contains("CODE_INVENTORY_ADJUSTMENTS"));

        String mainSrc = readFile(new File(javaRoot, "ui/main/MainActivity.java"));
        assertTrue(mainSrc.contains("ShiftClosingBottomSheet"));
        assertTrue(mainSrc.contains("StockAuditBottomSheet"));
        assertTrue(mainSrc.contains("DebtCollectionBottomSheet"));
        assertFalse(mainSrc.contains("cardExpiryAlertBanner"));
        assertTrue(mainSrc.contains("deletionWarning"));
        String inboxSrc=readFile(new File(javaRoot,"ui/main/NotificationsBottomSheet.java"));
        assertTrue(inboxSrc.contains("cardExpiryAlertBanner"));
        assertTrue(inboxSrc.contains("openStockAuditSheet(true)"));

        String salesSrc = readFile(new File(javaRoot, "ui/sales/SalesActivity.java"));
        assertTrue(salesSrc.contains("ShiftClosingBottomSheet"));

        String prodListSrc = readFile(new File(javaRoot, "ui/inventory/ProductListActivity.java"));
        assertTrue(prodListSrc.contains("StockAuditBottomSheet"));

        String partnersListSrc = readFile(new File(javaRoot, "ui/partners/PartnersListActivity.java"));
        assertTrue(partnersListSrc.contains("DebtCollectionBottomSheet"));

        String[] phaseCSheets = {
                "layout/sheet_shift_closing.xml",
                "layout/sheet_stock_audit.xml",
                "layout/sheet_debt_collection.xml"
        };
        for (String sheet : phaseCSheets) {
            String xml = readFile(new File(resRoot, sheet));
            assertTrue("Missing 20dp horizontal padding in " + sheet,
                    xml.contains("android:paddingHorizontal=\"20dp\""));
        }

        String shiftXml = readFile(new File(resRoot, "layout/sheet_shift_closing.xml"));
        String auditXml = readFile(new File(resRoot, "layout/sheet_stock_audit.xml"));
        String debtRowXml = readFile(new File(resRoot, "layout/item_debt_partner_row.xml"));
        assertTrue(shiftXml.contains("android:insetTop=\"0dp\""));
        assertTrue(auditXml.contains("android:insetTop=\"0dp\""));
        assertTrue(debtRowXml.contains("android:insetTop=\"0dp\""));
    }

    private File resolveJavaRoot() throws Exception {
        File direct = new File("src/main/java/com/hpp/accountantpro");
        if (direct.exists()) return direct.getCanonicalFile();
        return new File("app/src/main/java/com/hpp/accountantpro").getCanonicalFile();
    }

    private File resolveResRoot() throws Exception {
        File direct = new File("src/main/res");
        if (direct.exists()) return direct.getCanonicalFile();
        return new File("app/src/main/res").getCanonicalFile();
    }

    private String readFile(File f) throws Exception {
        assertTrue("Expected file to exist: " + f.getPath(), f.exists());
        return new String(Files.readAllBytes(f.toPath()));
    }
}
