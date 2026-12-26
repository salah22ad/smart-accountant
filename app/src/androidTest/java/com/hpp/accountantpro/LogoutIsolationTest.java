package com.hpp.accountantpro;

import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.utils.LocalSessionReset;
import org.junit.Test;
import static org.junit.Assert.*;

public class LogoutIsolationTest {
    @Test public void emptyRoomMetadataDoesNotBlockLoginButOrphanRecordsDo() {
        var ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var db=Room.inMemoryDatabaseBuilder(ctx,AppDatabase.class).build();
        try {
            assertFalse(LocalSessionReset.hasLocalRows(db));
            Box prior=new Box();
            prior.name="Old company";
            prior.isDeleted=true;
            db.boxDao().insert(prior);
            assertTrue(LocalSessionReset.hasLocalRows(db));
            db.clearAllTables();
            assertFalse(LocalSessionReset.hasLocalRows(db));
        } finally { db.close(); }
    }
}
