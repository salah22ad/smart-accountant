package com.hpp.accountantpro.utils;

import java.io.ByteArrayOutputStream;

final class ReceiptEnd {
    private ReceiptEnd() {}

    static void appendTo(ByteArrayOutputStream out) {
        // LF works on printers that ignore ESC d. Leave room for manual tearing too.
        for (int i = 0; i < 5; i++) out.write(0x0A);
        out.write(0x1D); // GS V 0: full cut at the beginning of a line
        out.write(0x56);
        out.write(0);
    }
}
