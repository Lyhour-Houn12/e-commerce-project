package com.ecommerce.project.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long productId;
    private String productName;
    private String description;
    private String image;
    /** Cloudinary public_id of {@link #image}, used to delete the old file when it is replaced. */
    private String imagePublicId;
    private Integer quantity;

    @Column(precision = 19, scale = 2)
    private BigDecimal price;
    /** Discount in percent, 0–100. */
    @Column(precision = 5, scale = 2)
    private BigDecimal discount;
    /** Selling price after the discount. */
    @Column(precision = 19, scale = 2)
    private BigDecimal specialPrice;

    /** Inactive products are hidden from the shop but kept for order and financial history. */
    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

    /** Who created the product (for history only; products belong to the business). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @OneToMany(mappedBy = "product")
    private List<CartItem> cartItems = new ArrayList<>();
}
