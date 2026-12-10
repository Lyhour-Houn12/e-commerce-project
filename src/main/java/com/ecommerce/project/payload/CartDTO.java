package com.ecommerce.project.payload;

import com.ecommerce.project.util.Money;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CartDTO {
    private Long cartId;
    private BigDecimal totalPrice = Money.ZERO;
    private List<ProductDTO> products = new ArrayList<>();
}
