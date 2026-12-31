package com.hpp.accountantpro.data;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Rule; import org.junit.Test; import org.junit.runner.RunWith;
import java.io.IOException; import java.util.Collections;
@RunWith(AndroidJUnit4.class)
public class Migration19To20Test {
    private static final String DB="mig-19-20-test";
    @Rule public MigrationTestHelper helper=new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),AppDatabase.class,
            Collections.emptyList(),new FrameworkSQLiteOpenHelperFactory());
    @Test public void chain18to20() throws IOException {
        helper.createDatabase(DB,18).close();
        helper.runMigrationsAndValidate(DB,20,true,AppDatabase.MIGRATION_18_19,AppDatabase.MIGRATION_19_20);
    }
    @Test public void direct19to20() throws IOException {
        helper.createDatabase(DB,19).close();
        helper.runMigrationsAndValidate(DB,20,true,AppDatabase.MIGRATION_19_20);
    }
}
