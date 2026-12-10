package com.ecommerce.project.payload;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * What the frontend needs to show an ABA PayWay payment.
 * <ul>
 *   <li>cards: build a form with {@code formFields} as hidden inputs, POST it to {@code actionUrl}
 *       (PayWay's checkout2-0.js plugin can show it as a popup).</li>
 *   <li>abapay_khqr: show {@code qrImage} (a data: URL), and {@code deeplink} on mobile.</li>
 * </ul>
 * Then poll GET /api/order/aba/{tranId}/status until paid, and place the order with
 * POST /api/order/users/payment/ABA and pgPaymentId = tranId.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AbaCheckoutResponse {
    private String tranId;
    private String paymentOption;
    private String amount;
    private String currency;

    // cards
    private String actionUrl;
    private Map<String, String> formFields;

    // abapay_khqr
    private String qrString;
    private String qrImage;
    private String deeplink;
}
