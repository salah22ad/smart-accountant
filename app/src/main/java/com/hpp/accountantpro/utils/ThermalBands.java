package com.hpp.accountantpro.utils;

import java.util.ArrayList;
import java.util.List;

/** Raster commands emitted by ThermalPrinterManager, split for lazy preview. */
final class ThermalBands {
    final int offset, stride, rows, gap;

    private ThermalBands(int offset, int stride, int rows, int gap) {
        this.offset = offset;
        this.stride = stride;
        this.rows = rows;
        this.gap = gap;
    }

    static List<ThermalBands> parse(byte[] bytes) {
        List<ThermalBands> bands = new ArrayList<>();
        int gap = 0;
        for (int i = 0; i < bytes.length;) {
            if (bytes[i] == 27 && i + 1 < bytes.length) {
                if (bytes[i + 1] == 100) gap = 16;
                i += bytes[i + 1] == 64 ? 2 : 3;
                continue;
            }
            if (i + 1 < bytes.length && bytes[i] == 29 && bytes[i + 1] == 86) break;
            if (i + 8 > bytes.length || bytes[i] != 29 || bytes[i+1] != 118 || bytes[i+2] != 48)
                throw new IllegalArgumentException("ESC/POS");
            int stride = (bytes[i+4] & 255) + ((bytes[i+5] & 255) << 8);
            int height = (bytes[i+6] & 255) + ((bytes[i+7] & 255) << 8);
            i += 8;
            if (stride == 0 || height == 0 || height > (bytes.length - i) / stride)
                throw new IllegalArgumentException("GS v 0");
            for (int row = 0; row < height; row += 128) {
                bands.add(new ThermalBands(i + row * stride, stride, Math.min(128, height - row), gap));
                gap = 0;
            }
            i += stride * height;
        }
        if (bands.isEmpty()) throw new IllegalArgumentException("Empty receipt");
        return bands;
    }
}
