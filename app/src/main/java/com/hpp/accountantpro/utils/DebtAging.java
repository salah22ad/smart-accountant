package com.hpp.accountantpro.utils;

import java.time.Instant;
import java.time.ZoneId;
import java.util.*;

public final class DebtAging {
    public static final int FUTURE = 3, UNKNOWN = 4;
    public static class Movement {
        public String partnerId, source, target, label;
        public long due;
        public double amount;
    }

    public static final class Part {
        public final String label;
        public final long due;
        public final int days, bucket;
        public long cents;

        private Part(String label, long due, long cents, long now) {
            this.label = label;
            this.due = due;
            this.cents = cents;
            days = (int)(day(now) - day(due));
            bucket = due <= 0 ? UNKNOWN : days < 0 ? FUTURE : days <= 30 ? 0 : days <= 60 ? 1 : 2;
        }

        private static long day(long ms) {
            return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
        }
    }

    public final List<Part> parts = new ArrayList<>();

    public DebtAging(List<Movement> movements, double balance, long now) {
        Map<String, Long> linked = new HashMap<>();
        long net = 0, paid = 0;
        for (Movement m : movements) {
            long value = Math.round(m.amount * 100);
            net += value;
            if (value >= 0) continue;
            paid -= value;
            if (m.target != null) linked.merge(m.target, -value, Long::sum);
        }
        long expected = Math.round(balance * 100);
        if (net != expected || expected <= 0) {
            parts.add(new Part(null, 0, expected, now));
            return;
        }
        // Reserve explicit payments and returns before allocating unlinked credits.
        for (Movement m : movements) {
            long value = Math.round(m.amount * 100);
            if (value <= 0) continue;
            long reserved = linked.getOrDefault(m.source, 0L);
            long applied = Math.min(value, reserved);
            if (applied > 0) linked.put(m.source, reserved - applied);
            paid -= applied;
            if (value > applied) parts.add(new Part(m.label, m.due, value - applied, now));
        }
        parts.sort(Comparator.comparingLong(p -> p.due));
        for (Part p : parts) {
            long applied = Math.min(paid, p.cents);
            paid -= applied;
            p.cents -= applied;
        }
        parts.removeIf(p -> p.cents == 0);
    }

    public double amount(int bucket) {
        long total = 0;
        for (Part p : parts) if (bucket == -1 || p.bucket == bucket) total += p.cents;
        return total / 100.0;
    }
}
