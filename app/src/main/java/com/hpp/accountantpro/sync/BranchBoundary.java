package com.hpp.accountantpro.sync;

import java.util.Set;

final class BranchBoundary {
    static boolean changed(String old, String next, boolean legacy,
                           Set<String> stores, Set<String> boxes,
                           Set<?> newStores, Set<?> newBoxes) {
        if (next == null || next.trim().isEmpty()) throw new IllegalArgumentException();
        if (old == null) return legacy;
        return !old.equals(next) || !newStores.containsAll(stores) || !newBoxes.containsAll(boxes);
    }
}
