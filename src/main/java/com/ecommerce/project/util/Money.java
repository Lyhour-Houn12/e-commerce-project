package com.ecommerce.project.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The one place that decides how money is rounded. Amounts are kept to 2 decimals and
 * rounded half-up; totals are sums of already-rounded lines, so a total always equals the
 * lines shown to the customer.
 */
public final class Money {
    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {
    }

    /** Rounds to 2 decimals; null becomes 0.00. */
    public static BigDecimal of(BigDecimal value) {
        return value == null ? ZERO : value.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal of(String value) {
        return of(new BigDecimal(value));
    }

    /** unitPrice × quantity, rounded. */
    public static BigDecimal lineTotal(BigDecimal unitPrice, int quantity) {
        return of(of(unitPrice).multiply(BigDecimal.valueOf(quantity)));
    }

    /** Price after a percentage discount (0–100), rounded. */
    public static BigDecimal discounted(BigDecimal price, BigDecimal discountPercent) {
        BigDecimal percent = discountPercent == null ? BigDecimal.ZERO : discountPercent;
        return of(of(price).multiply(HUNDRED.subtract(percent)).divide(HUNDRED, SCALE + 4, ROUNDING));
    }

    /** Amount in cents (for Stripe). */
    public static long toMinorUnits(BigDecimal amount) {
        return of(amount).movePointRight(SCALE).longValueExact();
    }

    public static boolean isPositive(BigDecimal amount) {
        return amount != null && amount.signum() > 0;
    }
}
