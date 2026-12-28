package com.hpp.accountantpro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.PosGuardHelper;
import com.hpp.accountantpro.utils.RoleManager;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

/**
 * اختبارات المحاكاة والتدقيق الآلي للمرحلة B (الدورة المالية اليومية + قيود POS + الشيتات):
 * 1. منع البيع بأقل من سعر التكلفة (KEY_PREVENT_SELL_BELOW_COST).
 * 2. تطبيق سقف خصم الموظف (maxDiscountPercent + canApplyDiscount) لكل دور وظيفي.
 * 3. ضابط المخزون السالب واستثناء الخدمات (SERVICE).
 * 4. التحقق الساكن من وجود postBoxTransferSync وحماية GmsBarcodeScanning وربط جميع شيتات المرحلة B.
 */
public class PhaseBVerificationTest {

    @Test
    public void posGuard_blocksSellingBelowCostWhenEnabled() {
        assertTrue(PosGuardHelper.isSellingBelowCostBlocked(true, 95.0, 100.0));
        assertFalse(PosGuardHelper.isSellingBelowCostBlocked(true, 100.0, 100.0));
        assertFalse(PosGuardHelper.isSellingBelowCostBlocked(true, 120.0, 100.0));
        assertFalse(PosGuardHelper.isSellingBelowCostBlocked(false, 50.0, 100.0));
        assertFalse(PosGuardHelper.isSellingBelowCostBlocked(true, 50.0, 0.0));
    }

    @Test
    public void posGuard_enforcesStaffMaxDiscountPercentAndPermissions() {
        User cashier = new User();
        RoleManager.applyTemplate(cashier, RoleManager.ROLE_CASHIER); // maxDiscountPercent = 5%
        assertTrue(PosGuardHelper.isDiscountAllowed(cashier, 1000.0, 50.0));   // 5.0%
        assertFalse(PosGuardHelper.isDiscountAllowed(cashier, 1000.0, 55.0));  // 5.5% > 5%
        assertTrue(PosGuardHelper.isDiscountAllowed(cashier, 1000.0, 0.0));

        User accountant = new User();
        RoleManager.applyTemplate(accountant, RoleManager.ROLE_ACCOUNTANT); // canApplyDiscount = false
        assertFalse(PosGuardHelper.isDiscountAllowed(accountant, 1000.0, 10.0));

        User admin = new User();
        admin.isSuperAdmin = true;
        RoleManager.grantAllPermissions(admin);
        assertTrue(PosGuardHelper.isDiscountAllowed(admin, 1000.0, 500.0));
        assertFalse(PosGuardHelper.isDiscountAllowed(admin, 1000.0, 1100.0)); // > subtotal
        assertEquals(12.5, PosGuardHelper.calculateDiscountPercent(200.0, 25.0), 0.001);
    }

    @Test
    public void posGuard_enforcesNegativeStockSettingAndAllowsServices() {
        assertTrue(PosGuardHelper.isStockSufficient(false, "GOODS", 5.0, 10.0));
        assertTrue(PosGuardHelper.isStockSufficient(false, "GOODS", 10.0, 10.0));
        assertFalse(PosGuardHelper.isStockSufficient(false, "GOODS", 11.0, 10.0));
        assertTrue(PosGuardHelper.isStockSufficient(true, "GOODS", 50.0, 0.0));
        assertTrue(PosGuardHelper.isStockSufficient(false, "SERVICE", 99.0, 0.0));
    }

    @Test
    public void phaseBArchitecture_allSheetsEngineAndGmsGuardsWired() throws Exception {
        File javaRoot = resolveJavaRoot();

        String engineSrc = readFile(new File(javaRoot, "accounting/AccountingEngine.java"));
        assertTrue(engineSrc.contains("postBoxTransferSync("));
        assertTrue(engineSrc.contains("postSalesReturnSync("));
        assertTrue(engineSrc.contains("postPurchaseReturnSync("));
        assertTrue(engineSrc.contains("return \"TRF\";"));

        String mainSrc = readFile(new File(javaRoot, "ui/main/MainActivity.java"));
        assertTrue(mainSrc.contains("QuickVoucherBottomSheet"));
        assertTrue(mainSrc.contains("QuickExpenseBottomSheet"));
        assertTrue(mainSrc.contains("InvoiceReturnBottomSheet"));
        assertTrue(mainSrc.contains("CashTransferBottomSheet"));
        assertTrue(mainSrc.contains("CurrencyManagerBottomSheet"));

        String salesSrc = readFile(new File(javaRoot, "ui/sales/SalesActivity.java"));
        assertTrue(salesSrc.contains("GmsHelper.isGmsAvailable"));
        assertTrue(salesSrc.contains("ProductPickerBottomSheet"));
        assertTrue(salesSrc.contains("InvoiceHeaderBottomSheet"));
        assertTrue(salesSrc.contains("InvoiceReturnBottomSheet"));

        String purchasesSrc = readFile(new File(javaRoot, "ui/purchases/PurchasesActivity.java"));
        assertTrue(purchasesSrc.contains("GmsHelper.isGmsAvailable"));
        assertTrue(purchasesSrc.contains("ProductPickerBottomSheet"));
        assertTrue(purchasesSrc.contains("InvoiceHeaderBottomSheet"));
        assertTrue(purchasesSrc.contains("InvoiceReturnBottomSheet"));
    }

    @Test
    public void phaseB6UiPolish_buttonsSheetsToolbarsAddTabAndCloseableTabsVerified() throws Exception {
        File resRoot = resolveResRoot();
        File javaRoot = resolveJavaRoot();

        // 1. Global MaterialButton style prevents vertical text clipping
        String stylesXml = readFile(new File(resRoot, "values/styles.xml"));
        assertTrue(stylesXml.contains("android:insetTop\">0dp"));
        assertTrue(stylesXml.contains("android:insetBottom\">0dp"));

        // 2. All 7 Phase B BottomSheets have 20dp horizontal padding
        String[] phaseBSheets = {
                "layout/sheet_quick_voucher.xml",
                "layout/sheet_quick_expense.xml",
                "layout/sheet_invoice_return.xml",
                "layout/sheet_cash_transfer.xml",
                "layout/sheet_currency_manager.xml",
                "layout/sheet_product_picker.xml",
                "layout/sheet_invoice_header.xml"
        };
        for (String sheet : phaseBSheets) {
            String xml = readFile(new File(resRoot, sheet));
            assertTrue("Missing 20dp horizontal padding in " + sheet,
                    xml.contains("android:paddingHorizontal=\"20dp\""));
        }

        // 3. No double ⋮ ⋮ overflow in Sales/Purchases menus
        String salesMenu = readFile(new File(resRoot, "menu/menu_sales.xml"));
        String purchasesMenu = readFile(new File(resRoot, "menu/menu_purchases.xml"));
        assertFalse(salesMenu.contains("action_more"));
        assertFalse(salesMenu.contains("ic_more_vert"));
        assertFalse(purchasesMenu.contains("action_more"));
        assertFalse(purchasesMenu.contains("ic_more_vert"));

        // 4. Keep the labeled add-tab control beside the tabs, before the pager.
        String salesLayout = readFile(new File(resRoot, "layout/activity_sales.xml"));
        String purchasesLayout = readFile(new File(resRoot, "layout/activity_purchases.xml"));
        for (String layout : new String[]{salesLayout, purchasesLayout}) {
            assertFalse(layout.contains("FloatingActionButton"));
            assertTrue(layout.contains("@string/invoice_add_tab"));
            int button = layout.indexOf("@+id/btnAddTab");
            assertTrue(layout.contains("tabs.TabLayout") && button > layout.indexOf("tabs.TabLayout"));
            assertTrue(button < layout.indexOf("widget.ViewPager2"));
        }
        assertFalse(salesMenu.contains("showAsAction=\"always\""));
        assertFalse(purchasesMenu.contains("showAsAction=\"always\""));

        // 5. Custom tab layout with red X close button + ViewModel/Activity wiring
        String tabLayout = readFile(new File(resRoot, "layout/item_invoice_tab.xml"));
        assertTrue(tabLayout.contains("btnCloseTab"));
        assertTrue(tabLayout.contains("error_color"));

        String vmSrc = readFile(new File(javaRoot, "ui/sales/SalesViewModel.java"));
        assertTrue(vmSrc.contains("requestCloseDraftTab("));
        assertTrue(vmSrc.contains("deleteDraftTabConfirmed("));

        String salesSrc = readFile(new File(javaRoot, "ui/sales/SalesActivity.java"));
        String purchasesSrc = readFile(new File(javaRoot, "ui/purchases/PurchasesActivity.java"));
        assertTrue(salesSrc.contains("handleCloseTab("));
        assertTrue(purchasesSrc.contains("handleCloseTab("));
        assertTrue(salesSrc.contains("ConfirmActionBottomSheet"));
        assertTrue(purchasesSrc.contains("ConfirmActionBottomSheet"));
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
