package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class ThermalBandsTest {
    @Test public void realWidthsAndEmbeddedCommandBytes() {
        for (int stride : new int[]{48,72}) {
            byte[] data = new byte[13 + stride * 129 + 4];
            byte[] prefix = {27,64,27,97,1,29,118,48,0,(byte)stride,0,(byte)129,0,29,86};
            System.arraycopy(prefix,0,data,0,prefix.length);
            data[data.length-4] = 29;
            data[data.length-3] = 86;
            List<ThermalBands> bands = ThermalBands.parse(data);
            assertEquals(2,bands.size());
            assertEquals(128,bands.get(0).rows);
            assertEquals(13+128*stride,bands.get(1).offset);
            assertEquals(1,bands.get(1).rows);
        }
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsTruncatedBitmap() {
        ThermalBands.parse(new byte[]{29,118,48,0,48,0,1,0,1});
    }
}
