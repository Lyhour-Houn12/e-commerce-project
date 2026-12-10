package com.ecommerce.project.service;

import com.ecommerce.project.entity.Payment;
import com.ecommerce.project.payload.AbaCheckoutResponse;
import com.ecommerce.project.payload.AbaStatusResponse;

import java.math.BigDecimal;
import java.util.Map;

public interface AbaPaywayService {
    String OPTION_CARDS = "cards";
    String OPTION_KHQR = "abapay_khqr";

    /** Starts a card or KHQR payment for the logged-in user's server-side cart. */
    AbaCheckoutResponse createCheckout(String paymentOption);

    /** Payment status of one of the logged-in user's transactions, refreshed from PayWay while pending. */
    AbaStatusResponse getStatus(String tranId);

    /** PayWay pushback. The body is only used to find the tran_id; the status is re-checked with PayWay. */
    void handleCallback(Map<String, Object> body);

    /**
     * Confirms that tranId is a paid PayWay transaction of this user for exactly this amount,
     * marks it used, and returns the Payment to attach to the order.
     */
    Payment consumeForOrder(String tranId, String email, BigDecimal cartTotal);
}
