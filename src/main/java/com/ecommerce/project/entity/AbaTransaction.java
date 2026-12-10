package com.ecommerce.project.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A payment started with ABA PayWay. Links PayWay's tran_id to the user and the exact amount
 * that was signed, so an order can only be placed with a payment that belongs to that user
 * and matches their cart.
 */
@Entity
@Table(name = "aba_transactions")
@Data
@NoArgsConstructor
public class AbaTransaction {

    public enum Status { PENDING, PAID, USED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String tranId;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    /** "cards" or "abapay_khqr". */
    @Column(nullable = false, length = 20)
    private String paymentOption;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.PENDING;

    private LocalDateTime createdAt;
    private LocalDateTime paidAt;
}
