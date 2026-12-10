package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderDTO {
    private Long orderId;
    private String email;
    private List<OrderITemDTO> orderItems = new ArrayList<>();
    private LocalDateTime orderDate;
    private PaymentDTO payment;
    private BigDecimal totalAmount;
    /** ACCEPTED, PROCESSING, SHIPPED, DELIVERED, CANCELLED or REFUNDED. */
    private String orderStatus;
    /** Statuses this order may be moved to next (for the admin status dropdown). */
    private List<String> nextStatuses = new ArrayList<>();
    private LocalDateTime statusUpdatedAt;
    private Long addressId;
}
