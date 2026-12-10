package com.ecommerce.project.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ABA PayWay settings (the "aba" block in application.yml).
 *
 * @param merchantId        PayWay merchant id
 * @param apiKey            API key used to sign requests (HMAC-SHA512)
 * @param rsaPublicKey      RSA public key. Not used by card or KHQR payments; PayWay only needs it
 *                          for the Payout API (encrypting "beneficiaries"). Kept here for that.
 * @param baseUrl           https://checkout-sandbox.payway.com.kh or https://checkout.payway.com.kh
 * @param currency          USD or KHR
 * @param callbackUrl       Public URL of /api/public/aba/callback. Leave empty on localhost:
 *                          PayWay can't reach it, and the status endpoint is polled instead.
 * @param qrImageTemplate   qr_image_template for the generate-qr API
 * @param qrLifetimeMinutes How long a KHQR code stays payable (PayWay minimum is 3)
 */
@ConfigurationProperties(prefix = "aba")
public record AbaPaywayProperties(
        String merchantId,
        String apiKey,
        String rsaPublicKey,
        String baseUrl,
        String currency,
        String callbackUrl,
        String qrImageTemplate,
        int qrLifetimeMinutes
) {
}
