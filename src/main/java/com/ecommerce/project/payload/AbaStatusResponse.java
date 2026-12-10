package com.ecommerce.project.payload;

/** Body of GET /api/order/aba/{tranId}/status. status is PENDING, PAID or USED (an order was placed). */
public record AbaStatusResponse(String tranId, String status, boolean paid) {
}
