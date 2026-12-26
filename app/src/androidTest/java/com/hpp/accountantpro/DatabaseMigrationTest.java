package com.hpp.accountantpro;

import com.hpp.accountantpro.data.AppDatabase;
import androidx.room.testing.MigrationTestHelper;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;

/**
 * P2-7: اختبار الترقية المتسلسلة لمخطط Room (3 → 7).
 * ملاحظة: 1.json و2.json غير موجودين في المستودع، لذا يغطي الاختبار أقدم مخطط متوفر (3).
 */
public class DatabaseMigrationTest {
    private static final String TEST_DB = "migration_test.db";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class);

    @Test
    public void migrate3To7_allTablesIntact() throws java.io.IOException {
        helper.createDatabase(TEST_DB, 3).close();
        // P1-1: MIGRATION_6_7 بوابة تصفير تطويري (تُلقي استثناءً عمداً) —
        // اختبار 6→7 منفصل عنده يتحقق من السلوك المقصود نفسه.
        try {
            helper.runMigrationsAndValidate(TEST_DB, 7, true,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7).close();
            // الوصول هنا يعني أن البيانات فارغة فمرّت البوابة — مقبول في بيئة اختبار نظيفة
        } catch (IllegalStateException expected) {
            // الرسالة يجب أن تشير إلى بوابة التصفير
            org.junit.Assert.assertTrue(expected.getMessage() != null
                    && expected.getMessage().contains("P1-1"));
        }
    }

    @Test public void migrateEverySupportedSchemaToCurrent() throws java.io.IOException {
        for (int version=7;version<13;version++) {
            String name = "upgrade_"+version;
            helper.createDatabase(name,version).close();
            helper.runMigrationsAndValidate(name,13,true,AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,AppDatabase.MIGRATION_9_10,
                    AppDatabase.MIGRATION_10_11,AppDatabase.MIGRATION_11_12,AppDatabase.MIGRATION_12_13).close();
        }
    }
}
