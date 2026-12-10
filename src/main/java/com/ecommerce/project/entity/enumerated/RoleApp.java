package com.ecommerce.project.entity.enumerated;

/**
 * The built-in roles. Role names are stored as text, so more roles (e.g. ROLE_MANAGER,
 * ROLE_ACCOUNTANT) can be added as data with their own permissions.
 */
public enum RoleApp {
    /** A customer. */
    ROLE_USER,
    /** The business owner: every permission. */
    ROLE_ADMIN
}
