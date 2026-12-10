package com.ecommerce.project.controller;

import com.ecommerce.project.payload.AbaCheckoutRequest;
import com.ecommerce.project.payload.AbaCheckoutResponse;
import com.ecommerce.project.payload.AbaStatusResponse;
import com.ecommerce.project.service.AbaPaywayService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * ABA PayWay flow:
 * 1. POST /api/cart/create (as for Stripe), then POST /api/order/aba/checkout {paymentOption}
 * 2. Show the card form or the KHQR code from the response
 * 3. Poll GET /api/order/aba/{tranId}/status until paid
 * 4. POST /api/order/users/payment/ABA with {addressId, pgPaymentId: tranId}
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AbaPaywayController {
    private final AbaPaywayService abaPaywayService;

    @PostMapping("/order/aba/checkout")
    public ResponseEntity<AbaCheckoutResponse> createCheckout(@RequestBody AbaCheckoutRequest request) {
        return new ResponseEntity<>(abaPaywayService.createCheckout(request.getPaymentOption()), HttpStatus.CREATED);
    }

    @GetMapping("/order/aba/{tranId}/status")
    public ResponseEntity<AbaStatusResponse> getStatus(@PathVariable String tranId) {
        return ResponseEntity.ok(abaPaywayService.getStatus(tranId));
    }

    /** PayWay pushback (return_url / callback_url). Public; the status is re-checked with PayWay. */
    @PostMapping("/public/aba/callback")
    public ResponseEntity<Map<String, String>> callback(@RequestBody(required = false) Map<String, Object> body) {
        abaPaywayService.handleCallback(body);
        return ResponseEntity.ok(Map.of("status", "received"));
    }
}
