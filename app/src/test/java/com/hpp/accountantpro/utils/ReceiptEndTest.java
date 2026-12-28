package com.hpp.accountantpro.utils;

import java.io.ByteArrayOutputStream;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;

public class ReceiptEndTest {
    @Test public void consecutiveReceiptsFeedAndCutOnceEach() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        ReceiptEnd.appendTo(out);
        out.write(2);
        ReceiptEnd.appendTo(out);
        assertArrayEquals(new byte[]{
                1,10,10,10,10,10,29,86,0,
                2,10,10,10,10,10,29,86,0
        }, out.toByteArray());
    }
}
