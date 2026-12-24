package com.hpp.accountantpro.utils;

/**
 * استثناء يُرمَى عند تجاوز حدود الاستخدام (Guest limit 1000, Free company limit 2000).
 * يحمل السبب (نوع الحد) لتوجيه المستخدم للرسالة الصحيحة.
 */
public class UsageLimitExceededException extends RuntimeException {
    
    public enum Reason {
        GUEST_LIMIT_REACHED,         // >= 1,000 عملية للضيف
        FREE_COMPANY_LIMIT_REACHED,   // >= 2,000 عملية للمنشأة المجانية
        EMPLOYEE_ROLE_LIMIT_REACHED    // موظف واحد لكل دور في الخطة المجانية
    }
    
    private final Reason reason;
    private final int currentCount;
    private final int maxAllowed;
    
    public UsageLimitExceededException(Reason reason, int currentCount, int maxAllowed) {
        super("Usage limit exceeded: " + reason.name() + " (current=" + currentCount + ", max=" + maxAllowed + ")");
        this.reason = reason;
        this.currentCount = currentCount;
        this.maxAllowed = maxAllowed;
    }
    
    public Reason getReason() { return reason; }
    public int getCurrentCount() { return currentCount; }
    public int getMaxAllowed() { return maxAllowed; }
}
