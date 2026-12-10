package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderITemDTO {
    private Long orderItemId;
    private ProductDTO product;
    private Integer quantity;
    private BigDecimal discount;
    private BigDecimal orderProductPrice;
    /** Full price before discounts at the time of sale (null for orders placed before promotions existed). */
    private BigDecimal listPrice;
    private String promotionName;
}
