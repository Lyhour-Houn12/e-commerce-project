package com.ecommerce.project.controller;

import com.ecommerce.project.config.AppConstants;
import com.ecommerce.project.payload.*;
import com.ecommerce.project.service.OrderService;
import com.ecommerce.project.service.StripePaymentService;
import com.ecommerce.project.util.AuthUtil;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("api")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final AuthUtil authUtil;
    private final StripePaymentService stripePaymentService;


    @PostMapping("/order/users/payment/{paymentMethod}")
    public ResponseEntity<?> orderProducts(@PathVariable String paymentMethod, @RequestBody OrderResponseDTO orderResponseDTO){
        String emailId = authUtil.loggedInEmail();
        OrderDTO order = orderService.placeOrder(
                emailId,
                orderResponseDTO.getAddressId(),
                paymentMethod,
                orderResponseDTO.getPgName(),
                orderResponseDTO.getPgResponseMessage(),
                orderResponseDTO.getPgPaymentId(),
                orderResponseDTO.getPgStatus()
        );
        return new ResponseEntity<>(order, HttpStatus.CREATED);
    }

    @PostMapping("/order/stripe-payment-client")
    public ResponseEntity<String> stripePaymentClient(@RequestBody StripePaymentDto stripePaymentDto) throws StripeException {
        PaymentIntent paymentIntent = stripePaymentService.createPaymentIntent(stripePaymentDto);
        return new ResponseEntity<>(paymentIntent.getClientSecret(), HttpStatus.CREATED);
    }


    @GetMapping("/admin/orders")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public ResponseEntity<OrderResponse> getAllOrders(
            @RequestParam(name = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER, required = false) Integer pageNumber,
            @RequestParam(name = "pageSize", defaultValue = AppConstants.PAGE_SIZE, required = false) Integer pageSize,
            @RequestParam(name = "sortBy", defaultValue = AppConstants.SORT_ORDERS_BY, required = false) String sortBy,
            @RequestParam(name = "sortOrder", defaultValue = AppConstants.SORT_DIR, required = false) String sortOrder
    ){
        return ResponseEntity.ok(orderService.getAllOrders(pageNumber, pageSize, sortBy, sortOrder));
    }

    /** Body: {"status": "PROCESSING"}. Only allowed transitions are accepted (see OrderStatus). */
    @PutMapping("/admin/orders/{orderId}/status")
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    public ResponseEntity<OrderDTO> updateOrderStatus(@PathVariable Long orderId, @RequestBody OrderStatusUpdateDTO status){
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, status.getStatus()));
    }
}
