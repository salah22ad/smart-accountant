package com.hpp.accountantpro.utils;

import java.time.Instant;
import java.time.ZoneId;
import java.util.*;

public final class DebtAging {
    public static final int FUTURE = 3, UNKNOWN = 4, TODAY = 5, LATE_1_30 = 6;
    public static class Movement {
        public String partnerId, source, target, label;
        public long due,principal;
        public int installments;
        public double amount;
    }

    public static final class Part {
        public final String label;
        public final long due;
        public final int days, bucket;
        public long cents;
        public final long scheduled;
        public final boolean installment;

        private Part(String label, long due, long cents, long now) {
            this(label,due,cents,now,0);
        }

        private Part(String label,long due,long cents,long now,long scheduled){
            this.installment=scheduled>0;
            this.scheduled=scheduled;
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
            long open=value-applied;
            if(open<=0) continue;
            if(m.installments<2 || m.installments>120 || m.principal<m.installments || m.principal>value || m.due<=0){
                parts.add(new Part(m.label,m.due,open,now));
                continue;
            }
            // A reversed down payment is due separately, never redistributed over future periods.
            if(open>m.principal) parts.add(new Part(m.label,m.due,open-m.principal,now));
            long settled=Math.max(0,m.principal-open);
            for(int i=0;i<m.installments;i++){
                long cents=Installments.amount(m.principal,m.installments,i);
                long used=Math.min(settled,cents);
                settled-=used;
                if(cents>used) parts.add(new Part(m.label+" • "+(i+1)+"/"+m.installments,
                        Installments.due(m.due,i),cents-used,now,cents));
            }
        }
        parts.sort(Comparator.comparingLong(p -> p.due));
        for (Part p : parts) {
            long applied = Math.min(paid, p.cents);
            paid -= applied;
            p.cents -= applied;
        }
        parts.removeIf(p -> p.cents == 0);
    }

    /** Future, today, 1–30, 31–60, 61+, and unreconciled. */
    public static int segment(Part part){
        if(part.bucket==UNKNOWN)return 5;
        if(part.days<0)return 0;
        if(part.days==0)return 1;
        return part.days<=30?2:part.days<=60?3:4;
    }

    public int dueInstallments(){
        int count=0;
        for(Part part:parts)if(part.installment && part.days>=0 && part.cents>0)count++;
        return count;
    }

    public static boolean matches(Part part,int filter){
        if(filter==TODAY)return segment(part)==1;
        if(filter==LATE_1_30)return segment(part)==2;
        return filter==-1 || part.bucket==filter;
    }

    public long reminderCents(int bucket){
        long sum=0;
        for(Part p:parts)if(p.due>0 && p.days>=0 && p.cents>0 && matches(p,bucket))
            sum=Math.addExact(sum,p.cents);
        return sum;
    }

    public double amount(int bucket) {
        long total = 0;
        for (Part p : parts) if (matches(p,bucket)) total = Math.addExact(total,p.cents);
        return total / 100.0;
    }
}
