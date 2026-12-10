package com.ecommerce.project.entity.enumerated;

/** What a promotion applies to. */
public enum PromotionScope {
    /** Every product in the shop. */
    ALL,
    /** Every product in the chosen categories. */
    CATEGORY,
    /** Only the chosen products. */
    PRODUCTS
}
