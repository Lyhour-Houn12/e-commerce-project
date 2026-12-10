package com.ecommerce.project.entity.enumerated;

/**
 * Everything the backend checks before letting someone into the back office.
 * Roles are named sets of these (role_permissions). ROLE_ADMIN always holds all of them;
 * future roles such as MANAGER or ACCOUNTANT get a subset.
 *
 * Add new permissions here as modules are built (inventory, purchasing, finance, reports...).
 */
public enum Permission {
    /** Required for every /api/admin/** endpoint. Customers never have it. */
    BACKOFFICE_ACCESS,

    PRODUCT_READ,
    PRODUCT_WRITE,
    CATEGORY_WRITE,
    PROMOTION_READ,
    PROMOTION_WRITE,

    ORDER_READ,
    ORDER_WRITE,
    CART_READ,

    USER_READ,
    USER_WRITE,

    DASHBOARD_READ,
    AUDIT_READ,
    SETTINGS_WRITE
}
