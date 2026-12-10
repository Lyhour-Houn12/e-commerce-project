package com.ecommerce.project.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "order_items")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderItemId;

    @ManyToOne
    @JoinColumn(name = "product_id")
    private Product product;
    @ManyToOne
    @JoinColumn(name = "order_id")
    private Order order;
    private Integer quantity;
    @Column(precision = 5, scale = 2)
    private BigDecimal discount;
    /** Unit price the customer paid. */
    @Column(precision = 19, scale = 2)
    private BigDecimal orderProductPrice;
    /** Full price before any discount, at the time of sale. */
    @Column(precision = 19, scale = 2)
    private BigDecimal listPrice;
    /** The promotion that priced this line, or null. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "promotion_id")
    private Promotion promotion;
}
