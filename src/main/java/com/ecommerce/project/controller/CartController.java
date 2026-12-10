package com.ecommerce.project.controller;

import com.ecommerce.project.payload.CartDTO;
import com.ecommerce.project.payload.CartItemDTO;
import com.ecommerce.project.service.CartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CartController {
    private final CartService cartService;

    @PostMapping("/cart/create")
    public ResponseEntity<String> addProductToCart(@Valid @RequestBody List<CartItemDTO> cartItems) {
        String cart = cartService.createOrUpdateCartWithItem(cartItems);
        return new ResponseEntity<>(cart, HttpStatus.CREATED);
    }

    @PostMapping("/carts/product/{productId}/quantity/{quantity}")
    public ResponseEntity<?> addProductToCart(@PathVariable Long productId, @PathVariable Integer quantity) {
        CartDTO cart = cartService.addProductToCart(productId, quantity);
        return new ResponseEntity<>(cart, HttpStatus.CREATED);
    }

    /** All carts in the system (back office). */
    @GetMapping("/admin/carts")
    @PreAuthorize("hasAuthority('CART_READ')")
    public ResponseEntity<List<CartDTO>> getCarts(){
        return ResponseEntity.ok(cartService.getCarts());
    }

    @GetMapping("/cart/{cartId}")
    public ResponseEntity<CartDTO> getCartById(@PathVariable Long cartId){
        return ResponseEntity.ok(cartService.getCartById(cartId));
    }

    @GetMapping("/carts/users/cart")
    public ResponseEntity<CartDTO> getCartsByUser(){
        return ResponseEntity.ok(cartService.getCurrentUserCart());
    }

    @PutMapping("/cart/products/{productId}/quantity/{operation}")
    public ResponseEntity<?> updateProduct(@PathVariable Long productId, @PathVariable String operation) {
        CartDTO cart = cartService.updateProductQuantityInCart(productId, operation.equalsIgnoreCase("delete") ? -1: 1);
        return new ResponseEntity<>(cart, HttpStatus.OK);
    }

    @DeleteMapping("/cart/{cartId}/product/{productId}")
    public ResponseEntity<?> removeProductFromCart(@PathVariable Long cartId, @PathVariable Long productId) {
        String removingCart = cartService.removeProductFromCurrentUserCart(cartId, productId);
        return new ResponseEntity<>(removingCart, HttpStatus.OK);
    }
}
