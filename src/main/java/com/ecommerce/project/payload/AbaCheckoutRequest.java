package com.ecommerce.project.payload;

import lombok.Data;

/** Body of POST /api/order/aba/checkout. */
@Data
public class AbaCheckoutRequest {
    /** "cards" (card form) or "abapay_khqr" (KHQR code). */
    private String paymentOption;
}
