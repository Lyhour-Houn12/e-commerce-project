package com.ecommerce.project.entity.enumerated;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Order lifecycle. Only the transitions listed here are allowed.
 * <pre>
 * ACCEPTED → PROCESSING → SHIPPED → DELIVERED → REFUNDED
 *     └──────────┴→ CANCELLED (before shipping; stock is returned)
 * </pre>
 */
public enum OrderStatus {
    ACCEPTED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    REFUNDED;

    private static final Map<OrderStatus, Set<OrderStatus>> NEXT = Map.of(
            ACCEPTED, EnumSet.of(PROCESSING, CANCELLED),
            PROCESSING, EnumSet.of(SHIPPED, CANCELLED),
            SHIPPED, EnumSet.of(DELIVERED),
            DELIVERED, EnumSet.of(REFUNDED),
            CANCELLED, EnumSet.noneOf(OrderStatus.class),
            REFUNDED, EnumSet.noneOf(OrderStatus.class));

    public boolean canMoveTo(OrderStatus next) {
        return NEXT.get(this).contains(next);
    }

    public Set<OrderStatus> nextStatuses() {
        return NEXT.get(this);
    }

    /** Accepts "SHIPPED", "shipped" or "Shipped". */
    public static OrderStatus parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Order status is required.");
        }
        try {
            return valueOf(value.trim().toUpperCase().replace(' ', '_'));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown order status: " + value);
        }
    }
}
