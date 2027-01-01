package com.hpp.accountantpro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.hpp.accountantpro.utils.UnitConversionHelper;
import com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec;
import com.hpp.accountantpro.utils.UnitConversionHelper.ValidationResult;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * اختبارات محاكاة وتدقيق آلي للمرحلة U.1 (وحدات التعبئة المتعددة + القيود الصارمة + MIGRATION_3_4).
 */
public class UnitConversionVerificationTest {

    @Test
    public void strictGuard_rejectsConversionFactorOneOrLess() {
        assertFalse(UnitConversionHelper.isValidDirectFactor(1.0));
        assertFalse(UnitConversionHelper.isValidDirectFactor(0.0));
        assertFalse(UnitConversionHelper.isValidDirectFactor(-5.0));
        assertTrue(UnitConversionHelper.isValidDirectFactor(24.0));

        List<UnitSpec> badCarton = Collections.singletonList(new UnitSpec("كرتون", 1.0));
        ValidationResult res = UnitConversionHelper.validatePackagingUnits("حبة", "111", badCarton);
        assertFalse(res.isValid());
        assertEquals(UnitConversionHelper.ERR_FACTOR_NOT_GREATER_THAN_ONE, res.code);
    }

    @Test
    public void strictGuard_rejectsBaseDuplicateSiblingDuplicateAndBarcodeCollisions() {
        // نفس اسم الوحدة الأساسية
        ValidationResult sameBase = UnitConversionHelper.validatePackagingUnits(
                "حبة", "111", Collections.singletonList(new UnitSpec("حبة", 12.0)));
        assertEquals(UnitConversionHelper.ERR_SAME_AS_BASE_UNIT, sameBase.code);

        // تكرار اسم وحدتين فرعيتين
        ValidationResult dupName = UnitConversionHelper.validatePackagingUnits(
                "حبة", "111", Arrays.asList(
                        new UnitSpec("كرتون", 12.0),
                        new UnitSpec("كرتون", 24.0)));
        assertEquals(UnitConversionHelper.ERR_DUPLICATE_UNIT_NAME, dupName.code);

        // تكرار باركود الوحدة الأساسية
        ValidationResult dupBaseBarcode = UnitConversionHelper.validatePackagingUnits(
                "حبة", "6291001", Collections.singletonList(
                        new UnitSpec("كرتون", 24.0, "6291001", 3400.0, 3200.0, 2400.0, true)));
        assertEquals(UnitConversionHelper.ERR_DUPLICATE_BARCODE, dupBaseBarcode.code);

        // تكرار باركود بين وحدتين
        ValidationResult dupUnitBarcode = UnitConversionHelper.validatePackagingUnits(
                "حبة", "6291001", Arrays.asList(
                        new UnitSpec("شدة", 6.0, "6291002", 850.0, 800.0, 600.0, false),
                        new UnitSpec("كرتون", 24.0, "6291002", 3400.0, 3200.0, 2400.0, true)));
        assertEquals(UnitConversionHelper.ERR_DUPLICATE_BARCODE, dupUnitBarcode.code);
    }

    @Test
    public void supportsMoreThanTwoUnitsAndChainedConversion() {
        double packFactor = UnitConversionHelper.resolveChainedFactor(6.0, 1.0); // 1 شدة = 6 حبات
        double cartonFactor = UnitConversionHelper.resolveChainedFactor(24.0, packFactor); // 1 كرتون = 24 شدة = 144 حبة
        assertEquals(6.0, packFactor, 0.0001);
        assertEquals(144.0, cartonFactor, 0.0001);

        List<UnitSpec> threeTier = Arrays.asList(
                new UnitSpec("شدة", packFactor, "BC-PACK", 850.0, 800.0, 600.0, false),
                new UnitSpec("كرتون", cartonFactor, "BC-CTN", 19500.0, 18500.0, 14400.0, true)
        );
        assertTrue(UnitConversionHelper.validatePackagingUnits("حبة", "BC-BASE", threeTier).isValid());
        assertEquals(288.0, UnitConversionHelper.toBaseQuantity(2.0, cartonFactor), 0.0001);
        assertEquals(100.0, UnitConversionHelper.calculateBaseUnitCost(2400.0, 24.0), 0.0001);
        assertEquals(3600.0, UnitConversionHelper.suggestUnitPrice(150.0, 24.0), 0.001);
    }

    @Test
    public void formatsSmartStockBreakdownCleanly() {
        List<UnitSpec> twoTier = Collections.singletonList(new UnitSpec("كرتون", 24.0));
        assertEquals("9 كرتون + 21 حبة", UnitConversionHelper.formatSmartStockBreakdown(237.0, "حبة", twoTier));
        assertEquals("2 كرتون", UnitConversionHelper.formatSmartStockBreakdown(48.0, "حبة", twoTier));
        assertEquals("15 حبة", UnitConversionHelper.formatSmartStockBreakdown(15.0, "حبة", twoTier));
        assertEquals("0 حبة", UnitConversionHelper.formatSmartStockBreakdown(0.0, "حبة", twoTier));

        List<UnitSpec> threeTier = Arrays.asList(
                new UnitSpec("شدة", 6.0),
                new UnitSpec("كرتون", 24.0)
        );
        assertEquals("10 كرتون + 1 شدة + 1 حبة", UnitConversionHelper.formatSmartStockBreakdown(247.0, "حبة", threeTier));
    }

    @Test
    public void verifiesRoomV4MigrationAndArabicPieceRenamedToHabba() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File resRoot = resolveDir("src/main/res", "app/src/main/res");

        String dbSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppDatabase.java").toPath()));
        assertTrue(dbSrc.contains("version = 24") && dbSrc.contains("MIGRATION_23_24") && dbSrc.contains("MIGRATION_22_23") && dbSrc.contains("MIGRATION_21_22") && dbSrc.contains("MIGRATION_20_21") && dbSrc.contains("MIGRATION_19_20") && dbSrc.contains("MIGRATION_18_19") && dbSrc.contains("MIGRATION_17_18") && dbSrc.contains("MIGRATION_16_17") && dbSrc.contains("MIGRATION_15_16") && dbSrc.contains("MIGRATION_14_15") && dbSrc.contains("MIGRATION_12_13") && dbSrc.contains("MIGRATION_13_14"));
        assertTrue(dbSrc.contains("ProductUnit.class"));
        assertTrue(dbSrc.contains("MIGRATION_3_4"));
        assertTrue(dbSrc.contains("productUnitDao()"));

        String arXml = new String(Files.readAllBytes(new File(resRoot, "values-ar/strings.xml").toPath()));
        assertTrue("Arabic 'piece' string must be updated to حبة", arXml.contains("<string name=\"piece\">حبة</string>"));
    }

    @Test
    public void phaseU3Architecture_engineRepositoryAndReportsUseConversionFactor() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");

        String engSrc = new String(Files.readAllBytes(new File(javaRoot, "accounting/AccountingEngine.java").toPath()));
        assertTrue(engSrc.contains("productUnitDao"));
        assertTrue(engSrc.contains("resolveFactorSync("));
        assertTrue(engSrc.contains("UnitConversionHelper.toBaseQuantity("));
        assertTrue(engSrc.contains("updateUnitCostsFromBaseSync("));

        String repoSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppRepository.java").toPath()));
        assertTrue(repoSrc.contains("findProductByBarcodeSync("));
        assertTrue(repoSrc.contains("getDefaultPurchaseUnitSync("));

        String dashSrc = new String(Files.readAllBytes(new File(javaRoot, "data/dao/DashboardDao.java").toPath()));
        assertTrue(dashSrc.contains("d.conversion_factor") && dashSrc.contains("topProducts("));
        assertTrue(dashSrc.contains("SUM(l.credit-l.debit)") && dashSrc.contains("@Query(INCOME)"));

        String repSrc = new String(Files.readAllBytes(new File(javaRoot, "data/dao/ReportsDao.java").toPath()));
        assertTrue(repSrc.contains("d.conversion_factor"));

        assertTrue(new File(javaRoot, "data/models/BarcodeMatch.java").exists());
    }

    @Test
    public void phaseU4Architecture_posReturnsAuditAndPrintingWiredForMultiUom() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File resRoot = resolveDir("src/main/res", "app/src/main/res");

        String svmSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/sales/SalesViewModel.java").toPath()));
        assertTrue(svmSrc.contains("addProductToInvoiceWithUnit("));
        assertTrue(svmSrc.contains("switchInvoiceItemUnit("));
        assertTrue(svmSrc.contains("findProductByBarcodeSync("));

        String fragSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/sales/InvoiceFragment.java").toPath()));
        assertTrue(fragSrc.contains("showUnitSwitchSheet("));
        assertTrue(fragSrc.contains("OptionPickerBottomSheet"));

        String pickerSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/sales/ProductPickerBottomSheet.java").toPath()));
        assertTrue(pickerSrc.contains("actPickerUnit"));
        assertTrue(pickerSrc.contains("formatSmartStockBreakdown("));

        String retSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/sales/InvoiceReturnBottomSheet.java").toPath()));
        assertTrue(retSrc.contains("detail.conversionFactor = factor;"));

        String auditSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/StockAuditBottomSheet.java").toPath()));
        assertTrue(auditSrc.contains("unitsBreakdownMap"));

        String pickerXml = new String(Files.readAllBytes(new File(resRoot, "layout/sheet_product_picker.xml").toPath()));
        assertTrue(pickerXml.contains("android:paddingHorizontal=\"20dp\""));
        assertTrue(pickerXml.contains("tilPickerUnit"));

        String addProdSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/AddProductActivity.java").toPath()));
        assertTrue(addProdSrc.contains("actMinStockUnit"));
        assertTrue(addProdSrc.contains("selectedMinStockUnitIndex = largestIdx"));
        assertEquals(120.0, UnitConversionHelper.toBaseQuantity(5.0, 24.0), 0.0001);
    }

    @Test
    public void phaseU5Stability_r8SafeCatalogDateRangesAndLedgerIntegrity() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File appDir = javaRoot.getParentFile().getParentFile().getParentFile().getParentFile().getParentFile().getParentFile();

        // 1. CatalogPrefsHelper must not use Gson TypeToken (R8 Full Mode safe)
        String catSrc = new String(Files.readAllBytes(new File(javaRoot, "utils/CatalogPrefsHelper.java").toPath()));
        assertFalse(catSrc.contains("TypeToken"));
        assertTrue(catSrc.contains("org.json.JSONArray"));

        // 2. proguard-rules.pro preserves TypeToken
        String pgSrc = new String(Files.readAllBytes(new File(appDir, "proguard-rules.pro").toPath()));
        assertTrue(pgSrc.contains("com.google.gson.reflect.TypeToken"));

        // 3. Date range bounds always valid (start <= end)
        long startToday = com.hpp.accountantpro.ui.main.MainViewModel.getStartOfTodayMillis();
        long endToday = com.hpp.accountantpro.ui.main.MainViewModel.getEndOfTodayMillis();
        long startWeek = com.hpp.accountantpro.ui.main.MainViewModel.getStartOfWeekSafeMillis();
        long startMonth = com.hpp.accountantpro.ui.main.MainViewModel.getStartOfMonthMillis();
        assertTrue(startToday <= endToday);
        assertTrue(startWeek <= startToday);
        assertTrue(startMonth <= startToday);

        // 4. AccountingEngine opening stock & opening account balance JEs
        String engSrc = new String(Files.readAllBytes(new File(javaRoot, "accounting/AccountingEngine.java").toPath()));
        assertTrue(engSrc.contains("OPENING_STOCK"));
        assertTrue(engSrc.contains("postAccountOpeningBalanceSync("));
    }

    @Test
    public void phaseS1Architecture_singleOwnerRoomV5AndProtectedMaxDevices() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File repoRoot = javaRoot.getParentFile().getParentFile().getParentFile().getParentFile().getParentFile().getParentFile().getParentFile();

        String dbSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppDatabase.java").toPath()));
        assertTrue(dbSrc.contains("version = 24") && dbSrc.contains("MIGRATION_23_24") && dbSrc.contains("MIGRATION_22_23") && dbSrc.contains("MIGRATION_21_22") && dbSrc.contains("MIGRATION_20_21") && dbSrc.contains("MIGRATION_19_20") && dbSrc.contains("MIGRATION_18_19") && dbSrc.contains("MIGRATION_17_18") && dbSrc.contains("MIGRATION_16_17") && dbSrc.contains("MIGRATION_15_16") && dbSrc.contains("MIGRATION_14_15") && dbSrc.contains("MIGRATION_12_13") && dbSrc.contains("MIGRATION_13_14"));
        assertTrue(dbSrc.contains("MIGRATION_4_5"));
        String onboarding = new String(Files.readAllBytes(new File(javaRoot,"data/cloud/CloudAuthRepository.java").toPath()));
        assertTrue(onboarding.contains("compData.put(\"ownerUid\", uid)") && onboarding.contains("memberData.put(\"role\", \"owner\")"));
        assertFalse(dbSrc.contains("admin.username = \"admin\""));

        String userSrc = new String(Files.readAllBytes(new File(javaRoot, "data/entities/User.java").toPath()));
        assertTrue(userSrc.contains("max_devices"));

        String prodSrc = new String(Files.readAllBytes(new File(javaRoot, "data/entities/Product.java").toPath()));
        assertTrue(prodSrc.contains("image_media_id"));
        assertTrue(prodSrc.contains("image_hash"));

    }

    @Test
    public void firebaseRules_restrictEmployeeDeviceUpdates() throws Exception {
        String rulesSrc = PhaseAVerificationTest.firebaseRules();
        assertTrue(rulesSrc.contains("employee_login_index"));
        assertTrue(rulesSrc.contains("affectedKeys().hasOnly(['devices', 'lastLoginAt', 'updatedAt', 'serverUpdatedAt'])"));
    }

    @Test
    public void phaseS2DeviceLimit_enforcesSingleAndMultiDeviceQuotaCleanly() throws Exception {
        // 1. max_devices = 1
        assertTrue(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(1, Collections.emptyList(), "dev-A"));
        assertTrue(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(1, Collections.singletonList("dev-A"), "dev-A"));
        assertFalse(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(1, Collections.singletonList("dev-A"), "dev-B"));

        // 2. max_devices = 2 (مدير تم توسيع حصته إلى جهازين)
        assertTrue(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(2, Collections.singletonList("dev-A"), "dev-B"));
        assertFalse(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(2, Arrays.asList("dev-A", "dev-B"), "dev-C"));
        // بعد إزالة أحد الجهازين يُسمح بدخول الجهاز الثالث
        assertTrue(com.hpp.accountantpro.data.models.ActiveDeviceInfo.isDeviceAllowed(2, Collections.singletonList("dev-B"), "dev-C"));

        // 3. Verify JSON roundtrip (R8-safe without Gson TypeToken)
        List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> sample = Arrays.asList(
                new com.hpp.accountantpro.data.models.ActiveDeviceInfo("dev-1", "Xiaomi Redmi Note 10", "21121119SG", "Android 13", 1765940000000L),
                new com.hpp.accountantpro.data.models.ActiveDeviceInfo("dev-2", "Samsung A54", "SM-A546E", "Android 14", 1765945000000L)
        );
        String json = com.hpp.accountantpro.data.models.ActiveDeviceInfo.toJsonString(sample);
        List<com.hpp.accountantpro.data.models.ActiveDeviceInfo> decoded = com.hpp.accountantpro.data.models.ActiveDeviceInfo.fromJsonString(json);
        assertEquals(2, decoded.size());
        assertEquals("dev-1", decoded.get(0).deviceId);
        assertEquals("Samsung A54", decoded.get(1).deviceName);

        // 4. Architecture & XML checks
        File resRoot = resolveDir("src/main/res", "app/src/main/res");
        String sheetXml = new String(Files.readAllBytes(new File(resRoot, "layout/sheet_device_limit.xml").toPath()));
        assertTrue(sheetXml.contains("android:paddingHorizontal=\"20dp\""));
        assertTrue(sheetXml.contains("rvActiveDevices"));
    }

    @Test
    public void phaseS3EmployeeAuth_normalizesEmailPhoneAndLookupKeys() throws Exception {
        // 1. Email normalization & lookup key
        assertEquals("cashier@enan.net", com.hpp.accountantpro.utils.EmployeeAuthHelper.normalizeEmail("  Cashier@ENAN.NET "));
        assertTrue(com.hpp.accountantpro.utils.EmployeeAuthHelper.isValidEmail("cashier@enan.net"));
        assertFalse(com.hpp.accountantpro.utils.EmployeeAuthHelper.isValidEmail("invalid-email"));

        String emKey = com.hpp.accountantpro.utils.EmployeeAuthHelper.buildLookupKeyForInput("Cashier@Enan.net");
        assertTrue(emKey.startsWith("em_"));
        assertTrue(emKey.length() >= 10 && emKey.length() <= 128);

        // 2. Phone normalization (Arabic digits, +, spaces, leading 00)
        assertEquals("967771234567", com.hpp.accountantpro.utils.EmployeeAuthHelper.normalizePhone("+967 771-234-567"));
        assertEquals("967771234567", com.hpp.accountantpro.utils.EmployeeAuthHelper.normalizePhone("00967 ٧٧١٢٣٤٥٦٧"));
        assertTrue(com.hpp.accountantpro.utils.EmployeeAuthHelper.isValidPhone("٧٧١٢٣٤٥٦٧"));
        assertFalse(com.hpp.accountantpro.utils.EmployeeAuthHelper.isValidPhone("12345"));

        String phKey1 = com.hpp.accountantpro.utils.EmployeeAuthHelper.buildLookupKeyForInput("+967 771-234-567");
        String phKey2 = com.hpp.accountantpro.utils.EmployeeAuthHelper.buildLookupKeyForInput("00967٧٧١٢٣٤٥٦٧");
        assertEquals(phKey1, phKey2);
        assertTrue(phKey1.startsWith("ph_"));

        // 3. Employee role never promoted to owner
        assertEquals("admin", com.hpp.accountantpro.utils.EmployeeAuthHelper.mapRoleCodeToCloudRole("ADMIN", false));
        assertEquals("cashier", com.hpp.accountantpro.utils.EmployeeAuthHelper.mapRoleCodeToCloudRole("CASHIER", false));

        // 4. Architecture checks
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        assertTrue(new File(javaRoot, "data/cloud/CloudEmployeeRepository.java").exists());
        String loginSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/auth/LoginActivity.java").toPath()));
        assertTrue(loginSrc.contains("CloudEmployeeRepository.authenticateEmployee("));
        String editorSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/settings/UserEditorBottomSheet.java").toPath()));
        assertTrue(editorSrc.contains("MemberDelivery.queue("));
        String outbox = new String(Files.readAllBytes(new File(javaRoot,"sync/MemberDelivery.java").toPath()));
        assertTrue(outbox.contains("CloudEmployeeRepository.saveEmployeeToCloud("));
        assertTrue(outbox.contains("dao.confirmMember("));
    }

    @Test
    public void phaseS4ImageMedia_compressionMathHashesAndWiring() throws Exception {
        assertEquals("prod_p123", com.hpp.accountantpro.utils.ImageMediaManager.buildProductMediaId("p123"));
        assertEquals("company_logo", com.hpp.accountantpro.utils.ImageMediaManager.buildCompanyMediaId("logo"));
        assertEquals("company_stamp", com.hpp.accountantpro.utils.ImageMediaManager.buildCompanyMediaId("company_stamp"));

        // Sample size downscaling for large camera photos (4000x3000 -> 8x -> <= 500px before exact scale to 360px)
        assertTrue(com.hpp.accountantpro.utils.ImageMediaManager.calculateSampleSize(4000, 3000, 360) >= 4);
        assertEquals(1, com.hpp.accountantpro.utils.ImageMediaManager.calculateSampleSize(300, 300, 360));

        // Adaptive low-quality JPEG guard
        assertEquals(com.hpp.accountantpro.utils.ImageMediaManager.PRIMARY_JPEG_QUALITY,
                com.hpp.accountantpro.utils.ImageMediaManager.selectAdaptiveJpegQuality(20 * 1024));
        assertEquals(com.hpp.accountantpro.utils.ImageMediaManager.FALLBACK_JPEG_QUALITY,
                com.hpp.accountantpro.utils.ImageMediaManager.selectAdaptiveJpegQuality(90 * 1024));

        // Deterministic SHA-256 hash
        String h1 = com.hpp.accountantpro.utils.ImageMediaManager.computeSha256Hex("safi-pro-img".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String h2 = com.hpp.accountantpro.utils.ImageMediaManager.computeSha256Hex("safi-pro-img".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(64, h1.length());
        assertEquals(h1, h2);

        // Architecture wiring verification
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        String addSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/AddProductActivity.java").toPath()));
        assertTrue(addSrc.contains("processAndPersistProductImage("));
        assertTrue(addSrc.contains("currentProduct.imageMediaId = selectedImageMediaId;"));

        String pvmSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/ProductViewModel.java").toPath()));
        assertTrue(pvmSrc.contains("ImageMediaManager.uploadMediaAsync("));

        String adSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/adapter/ProductListAdapter.java").toPath()));
        assertTrue(adSrc.contains("ImageMediaManager.loadIntoImageView("));

        String shopSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/settings/ShopProfileActivity.java").toPath()));
        assertTrue(shopSrc.contains("ImageMediaManager.persistCompressedImageFromUri("));
        assertTrue(shopSrc.contains("syncBrandMetadataToCloud("));
    }

    @Test
    public void phaseS5CloudSync_bidirectionalEngineBeaconAndLedgerReconciliation() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");

        assertTrue(new File(javaRoot, "sync/CloudSyncEngine.java").exists());
        assertTrue(new File(javaRoot, "sync/CloudSyncWorker.java").exists());
        assertTrue(new File(javaRoot, "sync/CloudBeaconWatcher.java").exists());

        String engSrc = new String(Files.readAllBytes(new File(javaRoot, "accounting/AccountingEngine.java").toPath()));
        assertTrue(engSrc.contains("public void recalculateDerivedBalancesSync()"));
        assertTrue(engSrc.contains("SyncManager.triggerSync(appContext)"));

        String cseSrc = new String(Files.readAllBytes(new File(javaRoot, "sync/CloudSyncEngine.java").toPath()));
        assertTrue(cseSrc.contains("recalculateDerivedBalancesSync()"));
        assertTrue(cseSrc.contains("sync_beacons"));
        assertTrue(cseSrc.contains("journal_entries"));
        assertTrue(cseSrc.contains("stock_movements"));
        assertTrue(cseSrc.contains("ImageMediaManager.downloadMediaAsync("));

        String smSrc = new String(Files.readAllBytes(new File(javaRoot, "sync/SyncManager.java").toPath()));
        assertTrue(smSrc.contains("CloudSyncWorker.class"));
        assertTrue(smSrc.contains("triggerSyncNow("));

        String mainSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/main/MainActivity.java").toPath()));
        assertTrue(new String(Files.readAllBytes(new File(javaRoot,"sync/AppSyncLifecycleManager.java").toPath())).contains("BEACON_WATCHER.start(appCtx)"));
        assertTrue(mainSrc.contains("CloudSyncEngine.addSyncListener("));
    }

    @Test
    public void phaseF1SapGovernance_enforcesLeafVouchersParentFilterSystemLockAndRoles() throws Exception {
        com.hpp.accountantpro.data.entities.Account assets =
                new com.hpp.accountantpro.data.entities.Account("الأصول", "1", "ASSET", "DEBIT", 1, false, null);
        com.hpp.accountantpro.data.entities.Account currAssets =
                new com.hpp.accountantpro.data.entities.Account("الأصول المتداولة", "11", "ASSET", "DEBIT", 2, false, assets.id);
        com.hpp.accountantpro.data.entities.Account cashBox =
                new com.hpp.accountantpro.data.entities.Account("النقدية بالصناديق", "1101", "ASSET", "DEBIT", 3, true, currAssets.id);
        com.hpp.accountantpro.data.entities.Account customers =
                new com.hpp.accountantpro.data.entities.Account("العملاء", "1103", "ASSET", "DEBIT", 3, false, currAssets.id);
        com.hpp.accountantpro.data.entities.Account custLeaf =
                new com.hpp.accountantpro.data.entities.Account("عميل تجريبي", "1103001", "ASSET", "DEBIT", 4, true, customers.id);
        com.hpp.accountantpro.data.entities.Account inventory =
                new com.hpp.accountantpro.data.entities.Account("المخزون", "1104", "ASSET", "DEBIT", 3, true, currAssets.id);
        com.hpp.accountantpro.data.entities.Account suppliers =
                new com.hpp.accountantpro.data.entities.Account("الموردون", "2101", "LIABILITY", "CREDIT", 3, false, null);
        com.hpp.accountantpro.data.entities.Account supLeaf =
                new com.hpp.accountantpro.data.entities.Account("مورد تجريبي", "2101001", "LIABILITY", "CREDIT", 4, true, suppliers.id);
        com.hpp.accountantpro.data.entities.Account adminExp =
                new com.hpp.accountantpro.data.entities.Account("مصروفات إدارية", "52", "EXPENSE", "DEBIT", 2, false, null);
        com.hpp.accountantpro.data.entities.Account rent =
                new com.hpp.accountantpro.data.entities.Account("إيجار المحل", "520201", "EXPENSE", "DEBIT", 4, true, adminExp.id);
        com.hpp.accountantpro.data.entities.Account customExp =
                new com.hpp.accountantpro.data.entities.Account("ضيافة", "520901", "EXPENSE", "DEBIT", 4, true, adminExp.id);
        com.hpp.accountantpro.data.entities.Account legacyLevelThree =
                new com.hpp.accountantpro.data.entities.Account("حساب قديم بالمستوى الثالث", "5202", "EXPENSE", "DEBIT", 3, true, adminExp.id);

        List<com.hpp.accountantpro.data.entities.Account> all = Arrays.asList(
                assets, currAssets, cashBox, customers, custLeaf, inventory, suppliers, supLeaf, adminExp, rent, customExp, legacyLevelThree);

        // 1. System account protection
        assertTrue(com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(assets));
        assertTrue(com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(rent));
        assertFalse(com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(customExp));

        // 2. Parent filter: ONLY grouping accounts (is_leaf=false), excluding 1103/2101/1101/1104 & leaf nodes
        List<com.hpp.accountantpro.data.entities.Account> parents =
                com.hpp.accountantpro.utils.SapAccountGuard.filterEligibleParentAccounts(all);
        assertFalse(parents.contains(assets)); // level 1 is not a manual parent
        assertTrue(parents.contains(currAssets));
        assertTrue(parents.contains(adminExp));
        assertFalse(parents.contains(cashBox));
        assertFalse(parents.contains(customers));
        assertFalse(parents.contains(suppliers));
        assertFalse(parents.contains(supLeaf));
        assertFalse(parents.contains(rent));

        // 3. Voucher general accounts: ONLY postable leaf accounts, excluding customers, suppliers, inventory & cash box
        List<com.hpp.accountantpro.data.entities.Account> voucherAccs =
                com.hpp.accountantpro.utils.SapAccountGuard.filterVoucherGeneralAccounts(all, cashBox.id);
        assertTrue(voucherAccs.contains(rent));
        assertTrue(voucherAccs.contains(customExp));
        assertFalse(voucherAccs.contains(legacyLevelThree));
        assertTrue(com.hpp.accountantpro.utils.SapAccountGuard.isEligibleVoucherGeneralAccount(all, rent.id, cashBox.id));
        assertFalse(com.hpp.accountantpro.utils.SapAccountGuard.isEligibleVoucherGeneralAccount(all, legacyLevelThree.id, cashBox.id));
        assertFalse(voucherAccs.contains(assets));
        assertFalse(voucherAccs.contains(currAssets));
        assertFalse(voucherAccs.contains(cashBox));
        assertFalse(voucherAccs.contains(customers));
        assertFalse(voucherAccs.contains(custLeaf));
        assertFalse(voucherAccs.contains(inventory));
        assertFalse(voucherAccs.contains(suppliers));
        assertFalse(voucherAccs.contains(supLeaf));

        // 4. Role access gate: Admin & Accountant only
        com.hpp.accountantpro.data.entities.User cashier = new com.hpp.accountantpro.data.entities.User();
        com.hpp.accountantpro.utils.RoleManager.applyTemplate(cashier, com.hpp.accountantpro.utils.RoleManager.ROLE_CASHIER);
        assertFalse(com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(cashier));

        com.hpp.accountantpro.data.entities.User accountant = new com.hpp.accountantpro.data.entities.User();
        com.hpp.accountantpro.utils.RoleManager.applyTemplate(accountant, com.hpp.accountantpro.utils.RoleManager.ROLE_ACCOUNTANT);
        assertTrue(com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(accountant));

        // 5. Room v6 migration present
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        String dbSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppDatabase.java").toPath()));
        assertTrue(dbSrc.contains("version = 24") && dbSrc.contains("MIGRATION_23_24") && dbSrc.contains("MIGRATION_22_23") && dbSrc.contains("MIGRATION_21_22") && dbSrc.contains("MIGRATION_20_21") && dbSrc.contains("MIGRATION_19_20") && dbSrc.contains("MIGRATION_18_19") && dbSrc.contains("MIGRATION_17_18") && dbSrc.contains("MIGRATION_16_17") && dbSrc.contains("MIGRATION_15_16") && dbSrc.contains("MIGRATION_14_15") && dbSrc.contains("MIGRATION_12_13") && dbSrc.contains("MIGRATION_13_14"));
        assertTrue(dbSrc.contains("MIGRATION_6_7") || dbSrc.contains("MIGRATION_5_6"));
    }

    @Test
    public void phaseF2RealtimeSync_nonCancellingQueueBeaconLifecycleAndStockFallback() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");

        String smSrc = new String(Files.readAllBytes(new File(javaRoot, "sync/SyncManager.java").toPath()));
        assertTrue(smSrc.contains("ExistingWorkPolicy.KEEP"));
        assertTrue(smSrc.contains("ExistingWorkPolicy.APPEND_OR_REPLACE"));
        assertTrue(smSrc.contains("triggerSyncAfterRemoteBeacon("));

        assertTrue(new File(javaRoot, "sync/AppSyncLifecycleManager.java").exists());
        String basicSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/base/BasicActivity.java").toPath()));
        assertTrue(basicSrc.contains("AppSyncLifecycleManager.onActivityStarted(this)"));
        assertTrue(basicSrc.contains("AppSyncLifecycleManager.onActivityStopped()"));

        String cseSrc = new String(Files.readAllBytes(new File(javaRoot, "sync/CloudSyncEngine.java").toPath()));
        assertTrue(cseSrc.contains("fetchCollectionSafe("));
        assertTrue(cseSrc.contains("commitBatchedWritesSafe("));
        assertTrue(cseSrc.contains("stockBalances"));
        assertTrue(cseSrc.contains("PENDING_RESYNC"));

        String repoSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppRepository.java").toPath()));
        assertTrue(repoSrc.contains("partner.isSynced = false;"));
        assertTrue(repoSrc.contains("partnerDao.insert(partner);\n            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);"));
    }

    @Test
    public void phaseF3EmployeesAndUserReorder_verifiesFieldOrderAndGl2103Link() throws Exception {
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File resRoot = resolveDir("src/main/res", "app/src/main/res");

        String ueXml = new String(Files.readAllBytes(new File(resRoot, "layout/sheet_user_editor.xml").toPath()));
        int idxName = ueXml.indexOf("etFullName");
        int idxPhone = ueXml.indexOf("etPhone");
        int idxEmail = ueXml.indexOf("etEmail");
        int idxPass = ueXml.indexOf("etPassword");
        assertTrue(idxName > 0 && idxName < idxPhone && idxPhone < idxEmail && idxEmail < idxPass);
        assertTrue(ueXml.contains("etJobDescription"));
        assertTrue(ueXml.contains("actLinkedEmployee"));

        assertTrue(new File(javaRoot, "ui/employees/EmployeesActivity.java").exists());
        assertTrue(new File(javaRoot, "ui/employees/EmployeeEditorBottomSheet.java").exists());
        String manifest = new String(Files.readAllBytes(new File(resRoot.getParentFile(), "AndroidManifest.xml").toPath()));
        assertTrue(manifest.contains(".ui.employees.EmployeesActivity"));

        String repoSrc = new String(Files.readAllBytes(new File(javaRoot, "data/AppRepository.java").toPath()));
        assertTrue(repoSrc.contains("createEmployeeWithAccountSync("));
        assertTrue(repoSrc.contains("AccountConstants.CODE_EMPLOYEES"));

        String cseSrc = new String(Files.readAllBytes(new File(javaRoot, "sync/CloudSyncEngine.java").toPath()));
        assertTrue(cseSrc.contains("compRef.collection(\"employees\")"));
    }

    @Test
    public void phaseF4Currencies_subunitsRialSymbolAndCollapsibleSheet() throws Exception {
        // 1. Auto subunits (Arabic & English)
        assertEquals("فلس", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("YER", true));
        assertEquals("Fils", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("YER", false));
        assertEquals("هللة", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("SAR", true));
        assertEquals("سنت", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("USD", true));
        assertEquals("قرش", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("EGP", true));
        assertEquals("بيسة", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("OMR", true));

        // 2. Rial Unicode Symbol (﷼) normalization
        assertEquals("\uFDFC", com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol("YER", "ر.ي"));
        assertEquals("\uFDFC", com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol("SAR", "ر.س"));
        assertEquals("$", com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol("USD", "$"));

        // 3. Collapsible Currency Sheet XML & Controller verification
        File resRoot = resolveDir("src/main/res", "app/src/main/res");
        String curXml = new String(Files.readAllBytes(new File(resRoot, "layout/sheet_currency_manager.xml").toPath()));
        assertTrue(curXml.contains("btnShowAddCurrencyForm"));
        assertTrue(curXml.contains("cardCurrencyForm"));
        assertTrue(curXml.contains("actCurSubunit"));
        assertTrue(curXml.contains("android:visibility=\"gone\""));

        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        String curJava = new String(Files.readAllBytes(new File(javaRoot, "ui/settings/CurrencyManagerBottomSheet.java").toPath()));
        assertTrue(curJava.contains("openAddForm()"));
        assertTrue(curJava.contains("collapseForm()"));
        assertTrue(curJava.contains("btn_save_currency_edit"));
        assertTrue(curJava.contains("btn_save_currency_new"));
        assertTrue(curJava.contains("SyncManager.triggerSync("));
    }

    @Test
    public void phaseF5NumericEngineHintsAndLanguage_verifiesFormattingParsingAndGuards() throws Exception {
        // 1. Arabic/Persian digit conversion to ASCII English digits
        assertEquals("5000.5", com.hpp.accountantpro.utils.NumericInputHelper.toAsciiDigits("٥٠٠٠٫٥"));
        assertEquals("1234567890", com.hpp.accountantpro.utils.NumericInputHelper.toAsciiDigits("۱۲۳۴۵۶۷۸۹۰"));

        // 2. Live thousands separator formatting
        assertEquals("5,000", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount("5000"));
        assertEquals("5,000.", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount("5000."));
        assertEquals("5,000.5", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount("5000.5"));
        assertEquals("5,000.89", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount("5000.89"));
        assertEquals("1,234,567", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount("١٢٣٤٥٦٧"));
        assertEquals("0.5", com.hpp.accountantpro.utils.NumericInputHelper.formatTypingAmount(".5"));

        // 3. Safe parsing (5,000 MUST parse as 5000.0, NEVER 5.0)
        assertEquals(5000.0, com.hpp.accountantpro.utils.NumericInputHelper.parseDouble("5,000", 0.0), 0.0001);
        assertEquals(5000.89, com.hpp.accountantpro.utils.NumericInputHelper.parseDouble("5,000.89", 0.0), 0.0001);
        assertEquals(12500.5, com.hpp.accountantpro.utils.NumericInputHelper.parseDouble("١٢,٥٠٠٫٥", 0.0), 0.0001);

        // 4. Smart invoice/display decimal formatting
        assertEquals("5,000", com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(5000.0));
        assertEquals("5,000.5", com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(5000.5));
        assertEquals("5,000.89", com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(5000.89));
        assertEquals("0", com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(-0.001));

        // 5. Monetary field detection (excludes barcode/phone/percent/factor)
        assertTrue(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etSellPrice"));
        assertTrue(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etAmount"));
        assertFalse(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etBarcode"));
        assertFalse(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etPhone"));
        assertFalse(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etMaxDiscount"));
        assertFalse(com.hpp.accountantpro.utils.NumericInputHelper.isMonetaryFieldName("etUnitRowFactor"));

        // 6. Architecture checks (empty invoice guard, stats card localization, hint helper)
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        String infSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/sales/InvoiceFragment.java").toPath()));
        assertTrue(infSrc.contains("if (currentItemCount <= 0)"));

        String scaSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/adapters/StatsCardAdapter.java").toPath()));
        assertTrue(scaSrc.contains("card.titleRes != 0 ? ctx.getString(card.titleRes)"));

        String mvmSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/main/MainViewModel.java").toPath()));
        assertTrue(mvmSrc.contains("localizedContext()"));
        assertTrue(mvmSrc.contains("R.string.total_sales"));
    }

    @Test
    public void phaseF6BarcodeStudio_ean13CheckDigitGenerationAndStudioWiring() throws Exception {
        // 1. Standard GS1 EAN-13 check digit verification
        assertEquals(3, com.hpp.accountantpro.utils.BarcodeGenerator.computeEan13CheckDigit("629104150021"));
        assertTrue(com.hpp.accountantpro.utils.BarcodeGenerator.isValidEan13("6291041500213"));
        assertFalse(com.hpp.accountantpro.utils.BarcodeGenerator.isValidEan13("6291041500219"));

        // 2. Auto-generated internal EAN-13 starts with 20, length 13, valid check digit
        String gen1 = com.hpp.accountantpro.utils.BarcodeGenerator.generateInternalEan13();
        String gen2 = com.hpp.accountantpro.utils.BarcodeGenerator.generateInternalEan13();
        assertEquals(13, gen1.length());
        assertTrue(gen1.startsWith("20"));
        assertTrue(com.hpp.accountantpro.utils.BarcodeGenerator.isValidEan13(gen1));
        assertTrue(com.hpp.accountantpro.utils.BarcodeGenerator.isValidEan13(gen2));

        // 3. Architecture & Manifest wiring checks
        File javaRoot = resolveDir("src/main/java/com/hpp/accountantpro", "app/src/main/java/com/hpp/accountantpro");
        File resRoot = resolveDir("src/main/res", "app/src/main/res");
        assertTrue(new File(javaRoot, "utils/BarcodeGenerator.java").exists());
        assertTrue(new File(javaRoot, "utils/BarcodeLabelManager.java").exists());
        assertTrue(new File(javaRoot, "ui/inventory/BarcodePrintActivity.java").exists());

        String manifest = new String(Files.readAllBytes(new File(resRoot.getParentFile(), "AndroidManifest.xml").toPath()));
        assertTrue(manifest.contains(".ui.inventory.BarcodePrintActivity"));

        String addSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/inventory/AddProductActivity.java").toPath()));
        assertTrue(addSrc.contains("generateUniqueBarcodeForField("));

        String thmSrc = new String(Files.readAllBytes(new File(javaRoot, "utils/ThermalPrinterManager.java").toPath()));
        assertTrue(thmSrc.contains("printBitmapLabels("));
    }

    private File resolveDir(String directPath, String modulePath) throws Exception {
        File direct = new File(directPath);
        if (direct.exists()) return direct.getCanonicalFile();
        return new File(modulePath).getCanonicalFile();
    }
}
