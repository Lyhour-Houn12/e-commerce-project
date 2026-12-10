package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProductDTO {
    private Long productId;
    private String productName;
    private String description;
    private String image;
    private Integer quantity;
    /** Full price. */
    private BigDecimal price;
    /** The product's own discount in percent (0–100), as set on the product. */
    private BigDecimal discount;
    /** Price after the product's own discount. */
    private BigDecimal specialPrice;

    // ---- What the customer pays now (read-only): the better of the product's own discount
    // ---- and any running promotion. In a cart, the price locked on the cart line.
    private BigDecimal salePrice;
    private BigDecimal saleDiscount;
    /** Name of the promotion behind salePrice, or null. */
    private String promotionName;
    /** Read-only for clients; use the activate/deactivate endpoints to change it. */
    private Boolean active;
}
