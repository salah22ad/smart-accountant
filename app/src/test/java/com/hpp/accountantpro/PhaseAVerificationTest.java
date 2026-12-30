package com.hpp.accountantpro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * اختبارات محاكاة وتدقيق آلي للمرحلة A (تعمل محلياً عبر ./gradlew testDebugUnitTest قبل كل دفع):
 * 1. تنسيق اسم الجهاز وتفادي التكرار.
 * 2. تجزئة كلمات المرور والتحقق منها عبر SecurityHelper.
 * 3. قالب صلاحيات المدير والكاشير عبر RoleManager.
 * 4. تغطية خط Cairo للغات العربية والإنجليزية والفرنسية وغيرها.
 * 5. خلو جميع ملفات styles/themes من المراجع الدائرية (?attr/...) المسببة للانهيار.
 * 6. تطابق 100% بين مفاتيح values/strings.xml و values-ar/strings.xml بدون تكرار.
 * 7. سلامة ملف cairo_variable.ttf كملف TrueType حقيقي وليس HTML.
 * 8. سلامة قواعد firestore.rules في مستودع Firebase.
 */
public class PhaseAVerificationTest {

    @Test
    public void deviceDisplayName_formatsCleanlyWithoutDuplicateManufacturer() {
        assertEquals("Xiaomi Redmi Note 13", DeviceInfoHelper.formatDeviceDisplayName("xiaomi", "Redmi Note 13"));
        assertEquals("Samsung SM-S928B", DeviceInfoHelper.formatDeviceDisplayName("samsung", "Samsung SM-S928B"));
        assertEquals("Pixel 9", DeviceInfoHelper.formatDeviceDisplayName("", "Pixel 9"));
    }

    @Test
    public void securityHelper_hashesAndVerifiesPasswordsConsistently() {
        String hash1 = SecurityHelper.hashPassword("SafiPro@2026");
        String hash2 = SecurityHelper.hashPassword("SafiPro@2026");
        assertEquals(hash1, hash2);
        assertTrue(SecurityHelper.checkPassword("SafiPro@2026", hash1));
        assertFalse(SecurityHelper.checkPassword("wrong_pass", hash1));
        assertNotEquals("SafiPro@2026", hash1);
    }

    @Test
    public void roleManager_grantsAllOwnerPermissionsAndRestrictsCashier() {
        User owner = new User();
        RoleManager.grantAllPermissions(owner);
        assertTrue(owner.canOpenPOS);
        assertTrue(owner.canAccessPurchases);
        assertTrue(owner.canAccessInventory);
        assertTrue(owner.canViewReports);
        assertTrue(owner.canManageUsers);
        assertTrue(owner.canAccessSettings);

        User cashier = new User();
        RoleManager.applyTemplate(cashier, RoleManager.ROLE_CASHIER);
        assertTrue(cashier.canOpenPOS);
        assertTrue(cashier.canCreateReceipt);
        assertFalse(cashier.canAccessPurchases);
        assertFalse(cashier.canManageUsers);
        assertFalse(cashier.canAccessSettings);
    }

    @Test
    public void appFontHelper_supportsCairoForArabicAndEnglish() {
        assertTrue(AppFontHelper.isCairoSupported("ar"));
        assertTrue(AppFontHelper.isCairoSupported("ar-YE"));
        assertTrue(AppFontHelper.isCairoSupported("en"));
        assertTrue(AppFontHelper.isCairoSupported("en_US"));
        assertFalse(AppFontHelper.isCairoSupported("zh"));
    }

    @Test
    public void stylesAndThemes_haveZeroCyclicSelfAttrReferences() throws Exception {
        File resDir = resolveAppResDir();
        File[] valueDirs = resDir.listFiles(f -> f.isDirectory() && f.getName().startsWith("values"));
        assertTrue("Expected res/values directories", valueDirs != null && valueDirs.length > 0);

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        for (File dir : valueDirs) {
            File[] xmlFiles = dir.listFiles((d, name) -> name.endsWith(".xml"));
            if (xmlFiles == null) continue;
            for (File xml : xmlFiles) {
                Document doc = dbf.newDocumentBuilder().parse(xml);
                NodeList styles = doc.getElementsByTagName("style");
                for (int i = 0; i < styles.getLength(); i++) {
                    Element styleEl = (Element) styles.item(i);
                    NodeList items = styleEl.getElementsByTagName("item");
                    for (int j = 0; j < items.getLength(); j++) {
                        Element item = (Element) items.item(j);
                        String attrName = item.getAttribute("name");
                        String bare = attrName.contains(":") ? attrName.substring(attrName.indexOf(':') + 1) : attrName;
                        String val = item.getTextContent() != null ? item.getTextContent().trim() : "";
                        assertFalse(
                                "Cyclic ?attr reference in " + xml.getName() + " style=" + styleEl.getAttribute("name") + " attr=" + attrName,
                                val.equals("?attr/" + bare) || val.equals("?android:attr/" + bare)
                        );
                    }
                }
            }
        }
    }

    @Test
    public void stringsXml_enAndArHaveExactParityAndNoDuplicates() throws Exception {
        File resDir = resolveAppResDir();
        Set<String> en = parseUniqueStringNames(new File(resDir, "values/strings.xml"));
        Set<String> ar = parseUniqueStringNames(new File(resDir, "values-ar/strings.xml"));
        assertEquals("EN and AR strings.xml must have 100% key parity", en, ar);
        assertTrue("Expected > 950 localized strings", en.size() > 950);
    }

    @Test
    public void cairoFont_isGenuineTrueTypeBinary() throws Exception {
        File resDir = resolveAppResDir();
        File cairoTtf = new File(resDir, "font/cairo_variable.ttf");
        assertTrue("cairo_variable.ttf must exist", cairoTtf.exists());
        byte[] bytes = Files.readAllBytes(cairoTtf.toPath());
        assertTrue("cairo_variable.ttf must be valid TrueType binary",
                bytes.length > 100_000 && bytes[0] == 0x00 && bytes[1] == 0x01 && bytes[2] == 0x00 && bytes[3] == 0x00);

    }

    static String firebaseRules() throws Exception {
        File repo = resolveAppResDir().getCanonicalFile().getParentFile().getParentFile().getParentFile().getParentFile();
        String override = System.getenv("SAFI_FIREBASE_RULES");
        File rules = override == null ? new File(repo.getParentFile(), "safi-firebase/firestore.rules") : new File(override);
        if (override == null) org.junit.Assume.assumeTrue("Checkout safi-firebase or set SAFI_FIREBASE_RULES", rules.isFile());
        return new String(Files.readAllBytes(rules.toPath()), java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    public void firebaseRules_protectGuestsAndCompanyCreation() throws Exception {
        String rules = firebaseRules();
        assertTrue(rules.contains("match /users/{uid}"));
        assertTrue(rules.contains("match /guests/{guestUid}"));
        assertTrue(rules.contains("match /companies/{companyId}"));
        assertTrue("Guest subcollections must be blocked", rules.contains("allow read, write: if false;"));
        assertTrue("Atomic WriteBatch company creation must use getAfter", rules.contains("getAfter("));
    }

    @Test
    public void phaseAGuards_googleSignInR8SafeAndNoGmsStrict() throws Exception {
        File resDir = resolveAppResDir();
        File javaRoot = new File(resDir.getParentFile(), "java/com/hpp/accountantpro");

        String loginSrc = new String(Files.readAllBytes(new File(javaRoot, "ui/auth/LoginActivity.java").toPath()));
        assertTrue("LoginActivity must reference R.string.default_web_client_id directly for R8 safety",
                loginSrc.contains("R.string.default_web_client_id"));
        assertFalse("LoginActivity must NOT use getIdentifier for default_web_client_id",
                loginSrc.contains("getIdentifier(\"default_web_client_id\""));

        String gmsSrc = new String(Files.readAllBytes(new File(javaRoot, "utils/GmsHelper.java").toPath()));
        assertTrue("GmsHelper must check ConnectionResult.SUCCESS", gmsSrc.contains("ConnectionResult.SUCCESS"));
        assertFalse("GmsHelper must NOT treat SERVICE_MISSING as available via isUserResolvableError",
                gmsSrc.contains("isUserResolvableError"));
    }

    private Set<String> parseUniqueStringNames(File file) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
        NodeList nodes = doc.getElementsByTagName("string");
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            String name = ((Element) nodes.item(i)).getAttribute("name");
            assertTrue("Duplicate string key '" + name + "' in " + file.getPath(), keys.add(name));
        }
        return keys;
    }

    private static File resolveAppResDir() throws Exception {
        File direct = new File("src/main/res");
        if (direct.exists()) return direct.getCanonicalFile();
        return new File("app/src/main/res").getCanonicalFile();
    }
}
