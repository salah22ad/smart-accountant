package com.hpp.accountantpro.utils;

import java.io.ByteArrayOutputStream;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThermalRasterTest {
    @Test public void mixedArabicReceiptsUseBoundedRasterBands() throws Exception {
        for (int width : new int[]{384, 576}) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ThermalPage page = new ThermalPage(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext(), width == 384 ? 32 : 48);
            page.text(new StringBuilder("فاتورة رقم 123\nصافي المبيعات ١٢٠٫٥٠\nUSD 25\nصندوق\nمرتجع\nشكرًا لكم"));
            page.write(out);
            byte[] data = out.toByteArray();
            int bands = 0;
            boolean ink = false;
            for (int i = 0; i < data.length; bands++) {
                assertEquals(29, data[i++]);
                assertEquals(118, data[i++]);
                assertEquals(48, data[i++]);
                assertEquals(0, data[i++]);
                assertEquals(width / 8, data[i++]);
                assertEquals(0, data[i++]);
                int height = data[i++] & 255;
                assertTrue(height > 0 && height <= 128);
                assertEquals(0, data[i++]);
                for (int j = 0; j < height * width / 8; j++) ink |= data[i++] != 0;
            }
            assertTrue(ink && bands > 1);
        }
    }
}
