package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Cart;
import com.ecommerce.project.entity.CartItem;
import com.ecommerce.project.entity.Product;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.CartDTO;
import com.ecommerce.project.payload.CartItemDTO;
import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.repository.CartItemRepository;
import com.ecommerce.project.repository.CartRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.service.CartService;
import com.ecommerce.project.service.PricingService;
import com.ecommerce.project.util.AuthUtil;
import com.ecommerce.project.util.Money;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Stock is only checked here, never changed: it is reduced once, when an order is placed
 * (see OrderServiceImpl#placeOrder). Cart totals are always recalculated from the items.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final CartItemRepository  cartItemRepository;
    private final ModelMapper modelMapper;
    private final AuthUtil authUtil;
    private final PricingService pricingService;

    @Override
    public CartDTO addProductToCart(Long productId, Integer quantity) {
        requirePositive(quantity);
        Cart cart = getOrCreateCurrentUserCart();
        Product product = findSellableProduct(productId);

        CartItem cartItem = cartItemRepository.findCartItemByProductIdAndCartId(cart.getCartId(), productId);
        if(cartItem != null){
            throw new APIException("Product " + product.getProductName() + " already exists in the cart");
        }
        ensureInStock(product, quantity);

        CartItem newCartItem = new CartItem();
        newCartItem.setProduct(product);
        newCartItem.setCart(cart);
        newCartItem.setQuantity(quantity);
        applyPrice(newCartItem, pricingService.priceOf(product));
        cartItemRepository.save(newCartItem);
        cart.getCartItems().add(newCartItem);

        recalculateTotal(cart);
        return getCartDTO(cart);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CartDTO> getCarts() {
        return cartRepository.findAll().stream().map(this::getCartDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CartDTO getCartById(Long cartId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "id", cartId));
        if (!authUtil.isAdmin() && !isOwnedByCurrentUser(cart)) {
            throw new ResourceNotFoundException("Cart", "id", cartId);
        }
        return getCartDTO(cart);
    }

    /** Also re-prices the cart, so the customer sees promotions that started or ended. */
    @Override
    public CartDTO getCurrentUserCart() {
        Cart cart = cartRepository.findCartByEmail(authUtil.loggedInEmail());
        if (cart == null) {
            return new CartDTO();
        }
        repriceCart(cart);
        return getCartDTO(cart);
    }

    /**
     * Changes the quantity of a product already in the current user's cart by
     * {@code quantity} (+1 or -1). Reaching 0 removes the item.
     */
    @Override
    public CartDTO updateProductQuantityInCart(Long productId, Integer quantity) {
        Cart cart = cartRepository.findCartByEmail(authUtil.loggedInEmail());
        if (cart == null) {
            throw new APIException("Your cart is empty");
        }
        Product product = findProduct(productId);
        CartItem cartItem = cart.getCartItems().stream()
                .filter(item -> item.getProduct().getProductId().equals(productId))
                .findFirst()
                .orElseThrow(() -> new APIException("Product " + product.getProductName() + " is not in the cart"));

        int newQuantity = cartItem.getQuantity() + quantity;
        if(newQuantity < 0){
            throw new APIException("The resulting quantity cannot be negative");
        }
        if (quantity > 0) {
            ensureSellable(product);
            ensureInStock(product, newQuantity);
        }

        if (newQuantity == 0) {
            cart.getCartItems().remove(cartItem); // orphanRemoval deletes the row
        } else {
            cartItem.setQuantity(newQuantity);
        }
        repriceCart(cart);
        return getCartDTO(cart);
    }

    @Override
    public String removeProductFromCurrentUserCart(Long cartId, Long productId) {
        cartRepository.findCartByEmailAndCartId(authUtil.loggedInEmail(), cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "id", cartId));
        return deleteProductFromCart(cartId, productId);
    }

    @Override
    public String deleteProductFromCart(Long cartId, Long productId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "id", cartId));
        boolean removed = cart.getCartItems().removeIf(item -> item.getProduct().getProductId().equals(productId));
        if (!removed) {
            throw new APIException("Product " + productId + " does not exist");
        }
        recalculateTotal(cart);
        return "Product with ID " + productId + " has been removed from the cart.";
    }

    /** Re-prices a product in a cart after the product's price or discount changed. */
    @Override
    public void updateProductInCart(Long cartId, Long productId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "id", cartId));
        Product product = findProduct(productId);
        boolean inCart = cart.getCartItems().stream()
                .anyMatch(item -> item.getProduct().getProductId().equals(productId));
        if (!inCart) {
            throw new APIException("Product " + product.getProductName() + " does not exist");
        }
        repriceCart(cart);
    }

    @Override
    public void repriceCart(Cart cart) {
        PricingService.Snapshot pricing = pricingService.snapshot();
        cart.getCartItems().forEach(item -> applyPrice(item, pricing.priceOf(item.getProduct())));
        recalculateTotal(cart);
    }

    private static void applyPrice(CartItem item, PricingService.Price price) {
        item.setProductPrice(price.unitPrice());
        item.setDiscount(price.discountPercent());
        item.setPromotion(price.promotion());
    }

    /** Replaces the current user's server-side cart with the items from the browser cart. */
    @Override
    public String createOrUpdateCartWithItem(List<CartItemDTO> cartItems) {
        if (cartItems == null || cartItems.isEmpty()) {
            throw new APIException("Cart is empty.");
        }
        Cart cart = getOrCreateCurrentUserCart();
        cart.getCartItems().clear();
        cartRepository.flush(); // delete the old rows before inserting the new ones
        PricingService.Snapshot pricing = pricingService.snapshot();

        for(CartItemDTO cartItemDTO : cartItems){
            Integer quantity = cartItemDTO.getQuantity();
            requirePositive(quantity);
            Product product = findSellableProduct(cartItemDTO.getProductId());
            ensureInStock(product, quantity);

            CartItem cartItem = new CartItem();
            cartItem.setProduct(product);
            cartItem.setCart(cart);
            cartItem.setQuantity(quantity);
            applyPrice(cartItem, pricing.priceOf(product));
            cart.getCartItems().add(cartItem);
        }
        recalculateTotal(cart);
        cartRepository.save(cart);
        return "Cart created or deleted with new items successfully";
    }

    /** Total = sum of rounded line totals. */
    static BigDecimal totalOf(List<CartItem> items) {
        return items.stream()
                .map(item -> Money.lineTotal(item.getProductPrice(), item.getQuantity()))
                .reduce(Money.ZERO, BigDecimal::add);
    }

    private void recalculateTotal(Cart cart) {
        cart.setTotalPrice(totalOf(cart.getCartItems()));
    }

    @NonNull
    private CartDTO getCartDTO(Cart cart) {
        CartDTO cartDTO = new CartDTO();
        cartDTO.setCartId(cart.getCartId());
        cartDTO.setTotalPrice(Money.of(cart.getTotalPrice()));
        cartDTO.setProducts(cart.getCartItems().stream()
                .map(item ->{
                    ProductDTO product =  modelMapper.map(item.getProduct(), ProductDTO.class);
                    product.setQuantity(item.getQuantity());
                    // The price locked on the cart line.
                    product.setSalePrice(Money.of(item.getProductPrice()));
                    product.setSaleDiscount(Money.of(item.getDiscount()));
                    product.setPromotionName(item.getPromotion() == null ? null : item.getPromotion().getName());
                    return product;
                })
                .toList());
        return cartDTO;
    }

    private Cart getOrCreateCurrentUserCart(){
        Cart cartUser = cartRepository.findCartByEmail((authUtil.loggedInEmail()));
        if(cartUser != null){
            return cartUser;
        }
        Cart newCart = new Cart();
        newCart.setUser(authUtil.loggedUser());
        newCart.setTotalPrice(Money.ZERO);
        return cartRepository.save(newCart);
    }

    private boolean isOwnedByCurrentUser(Cart cart) {
        return cart.getUser() != null && cart.getUser().getUserId().equals(authUtil.loggedInUserId());
    }

    private Product findProduct(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", productId));
    }

    private Product findSellableProduct(Long productId) {
        Product product = findProduct(productId);
        ensureSellable(product);
        return product;
    }

    private static void ensureSellable(Product product) {
        if (!product.isActive()) {
            throw new APIException(product.getProductName() + " is no longer available");
        }
    }

    private static void requirePositive(Integer quantity) {
        if (quantity == null || quantity < 1) {
            throw new APIException("Quantity must be at least 1");
        }
    }

    private static void ensureInStock(Product product, int requestedQuantity) {
        int available = product.getQuantity() == null ? 0 : product.getQuantity();
        if (available == 0) {
            throw new APIException(product.getProductName() + " is not available");
        }
        if (available < requestedQuantity) {
            throw new APIException("Only " + available + " of " + product.getProductName() + " left in stock");
        }
    }
}
