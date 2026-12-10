package com.ecommerce.project.entity;

import com.ecommerce.project.util.Money;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "carts")
@Getter
@Setter
@NoArgsConstructor
public class Cart {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long cartId;

    @OneToOne
    @JoinColumn(name = "user_id")
    private User user;

    @OneToMany(mappedBy = "cart", cascade = {CascadeType.PERSIST, CascadeType.MERGE,  CascadeType.REFRESH}, orphanRemoval = true)
    private List<CartItem> cartItems = new ArrayList<>();

    @Column(precision = 19, scale = 2)
    private BigDecimal totalPrice = Money.ZERO;
}
