package com.ecommerce.project.service;

import com.ecommerce.project.payload.StripePaymentDto;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;

public interface StripePaymentService {
    String CURRENCY = "usd";
    String METADATA_EMAIL = "email";

    /**
     * Creates a PaymentIntent for the logged-in user's server-side cart. The amount,
     * currency and email come from the server; only name/address/description are taken
     * from the request.
     */
    PaymentIntent createPaymentIntent(StripePaymentDto stripePaymentDto) throws StripeException;

    PaymentIntent retrievePaymentIntent(String paymentIntentId) throws StripeException;
}
