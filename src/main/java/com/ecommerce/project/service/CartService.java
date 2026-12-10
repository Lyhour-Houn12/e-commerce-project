package com.ecommerce.project.service;

import com.ecommerce.project.entity.Cart;
import com.ecommerce.project.payload.CartDTO;
import com.ecommerce.project.payload.CartItemDTO;

import java.util.List;

public interface CartService {
    CartDTO addProductToCart(Long productId, Integer quantity);

    /** Every cart in the system. Admin only. */
    List<CartDTO> getCarts();

    /** A cart by id, if it belongs to the current user (admins can read any cart). */
    CartDTO getCartById(Long cartId);

    /** The current user's cart, or an empty cart if they don't have one yet. */
    CartDTO getCurrentUserCart();

    CartDTO updateProductQuantityInCart(Long productId, Integer quantity);

    /** Removes a product from the current user's own cart. */
    String removeProductFromCurrentUserCart(Long cartId, Long productId);

    /** Internal: removes a product from any cart, e.g. when the product is deleted. No ownership check. */
    String deleteProductFromCart(Long cartId, Long productId);

    void updateProductInCart(Long cartId, Long productId);

    /**
     * Re-prices every line of the cart at today's prices (product discounts and running
     * promotions) and recalculates the total. Called before a payment is started, so the
     * amount paid is the amount the order is placed for.
     */
    void repriceCart(Cart cart);

    String createOrUpdateCartWithItem(List<CartItemDTO> cartItems);
}
