package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.*;
import com.ecommerce.project.entity.enumerated.OrderStatus;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.OrderDTO;
import com.ecommerce.project.payload.OrderITemDTO;
import com.ecommerce.project.payload.OrderResponse;
import com.ecommerce.project.payload.PaymentDTO;
import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.repository.*;
import com.ecommerce.project.service.AbaPaywayService;
import com.ecommerce.project.service.AuditService;
import com.ecommerce.project.service.OrderService;
import com.ecommerce.project.service.StripePaymentService;
import com.ecommerce.project.util.Money;
import com.ecommerce.project.util.Pagination;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
    private static final Logger logger = LoggerFactory.getLogger(OrderServiceImpl.class);
    private static final String AUDIT_TYPE = "ORDER";

    private final OrderRepository orderRepository;
    private final CartRepository cartRepository;
    private final AddressRepository addressRepository;
    private final PaymentRepository paymentRepository;
    private final OrderItemRepository orderItemRepository;
    private final StripePaymentService stripePaymentService;
    private final AbaPaywayService abaPaywayService;
    private final AuditService auditService;
    private final ModelMapper modelMapper;

    /**
     * Turns the user's server-side cart into an order. The payment is verified with the
     * payment provider (Stripe or ABA PayWay) first; whatever pgStatus/pgResponseMessage the
     * client sends is ignored.
     */
    @Override
    public OrderDTO placeOrder(String emailId, Long addressId,
                               String paymentMethod, String pgName,
                               String pgResponseMessage, String pgPaymentId, String pgStatus) {
        Cart cart = cartRepository.findCartByEmail(emailId);
        if(cart == null || cart.getCartItems().isEmpty()){
            throw new APIException("Cart is empty.");
        }
        List<CartItem> cartItems = new ArrayList<>(cart.getCartItems());

        if (addressId == null) {
            throw new APIException("Choose a delivery address.");
        }
        Address address = addressRepository.findById(addressId)
                .filter(found -> found.getUser() != null && emailId.equals(found.getUser().getEmail()))
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));

        BigDecimal totalAmount = CartServiceImpl.totalOf(cartItems);
        Payment payment = verifyPayment(paymentMethod, pgPaymentId, totalAmount, emailId);

        // Take the stock now, once. Not enough stock rolls the whole order back.
        for (CartItem item : cartItems) {
            Product product = item.getProduct();
            if (!product.isActive()) {
                throw new APIException(product.getProductName() + " is no longer available");
            }
            int available = product.getQuantity() == null ? 0 : product.getQuantity();
            if (available < item.getQuantity()) {
                throw new APIException("Only " + available + " of " + product.getProductName() + " left in stock");
            }
            product.setQuantity(available - item.getQuantity());
        }

        LocalDateTime now = LocalDateTime.now();
        Order order = new Order();
        order.setEmail(emailId);
        order.setOrderDate(now);
        order.setTotalAmount(totalAmount);
        order.setOrderStatus(OrderStatus.ACCEPTED);
        order.setStatusUpdatedAt(now);
        order.setAddress(address);

        payment.setOrder(order);
        payment = paymentRepository.save(payment);
        order.setPayment(payment);
        Order savedOrder = orderRepository.save(order);

        for(CartItem cartItem : cartItems){
            OrderItem orderItem = new OrderItem();
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setProduct(cartItem.getProduct());
            orderItem.setDiscount(cartItem.getDiscount());
            orderItem.setOrderProductPrice(Money.of(cartItem.getProductPrice()));
            orderItem.setListPrice(Money.of(cartItem.getProduct().getPrice()));
            orderItem.setPromotion(cartItem.getPromotion());
            orderItem.setOrder(savedOrder);
            savedOrder.getOrderItems().add(orderItemRepository.save(orderItem));
        }

        // Empty the cart (orphanRemoval deletes the rows).
        cart.getCartItems().clear();
        cart.setTotalPrice(Money.ZERO);

        OrderDTO orderDTO = toDto(savedOrder);
        auditService.record("CREATE", AUDIT_TYPE, savedOrder.getOrderId(),
                "Order placed by " + emailId + " for " + totalAmount + " via " + payment.getPaymentMethod(), null, orderDTO);
        return orderDTO;
    }

    private Payment verifyPayment(String paymentMethod, String pgPaymentId, BigDecimal totalAmount, String emailId) {
        if ("aba".equalsIgnoreCase(paymentMethod)) {
            return abaPaywayService.consumeForOrder(pgPaymentId, emailId, totalAmount);
        }
        if (!"stripe".equalsIgnoreCase(paymentMethod)) {
            throw new APIException("Payment method " + paymentMethod + " is not supported.");
        }
        if (pgPaymentId == null || pgPaymentId.isBlank()) {
            throw new APIException("Missing payment reference.");
        }
        if (paymentRepository.existsByPgPaymentId(pgPaymentId)) {
            throw new APIException("This payment has already been used for an order.");
        }

        PaymentIntent intent;
        try {
            intent = stripePaymentService.retrievePaymentIntent(pgPaymentId);
        } catch (StripeException e) {
            logger.warn("Could not retrieve Stripe PaymentIntent {}: {}", pgPaymentId, e.getMessage());
            throw new APIException("We couldn't verify the payment with Stripe.");
        }

        boolean paid = "succeeded".equals(intent.getStatus());
        boolean rightAmount = Objects.equals(intent.getAmount(), Money.toMinorUnits(totalAmount));
        boolean rightCurrency = StripePaymentService.CURRENCY.equalsIgnoreCase(intent.getCurrency());
        boolean rightCustomer = intent.getMetadata() != null
                && emailId.equalsIgnoreCase(intent.getMetadata().get(StripePaymentService.METADATA_EMAIL));
        if (!paid || !rightAmount || !rightCurrency || !rightCustomer) {
            logger.warn("Rejected Stripe payment {} for {}: paid={}, amount={}, currency={}, customer={}",
                    pgPaymentId, emailId, paid, rightAmount, rightCurrency, rightCustomer);
            throw new APIException("Payment was not completed for this cart.");
        }

        Payment payment = new Payment("Stripe", intent.getId(), intent.getStatus(), "Payment verified with Stripe", "Stripe");
        payment.setAmount(Money.of(BigDecimal.valueOf(intent.getAmount()).movePointLeft(2)));
        payment.setCurrency(intent.getCurrency().toUpperCase());
        payment.setPaidAt(LocalDateTime.now());
        return payment;
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getAllOrders(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        Pageable pageDetails = Pagination.fromOneBased(pageNumber, pageSize, Pagination.sort(sortBy, sortOrder));
        Page<Order> pageOrders = orderRepository.findAll(pageDetails);
        return OrderResponse.builder()
                .content(pageOrders.getContent().stream().map(this::toDto).toList())
                .pageNumber(pageOrders.getNumber() + 1)
                .pageSize(pageOrders.getSize())
                .totalElements(pageOrders.getTotalElements())
                .totalPages(pageOrders.getTotalPages())
                .lastPage(pageOrders.isLast())
                .build();
    }

    @Override
    public OrderDTO updateOrderStatus(Long orderId, String status) {
        OrderStatus next;
        try {
            next = OrderStatus.parse(status);
        } catch (IllegalArgumentException e) {
            throw new APIException(e.getMessage());
        }
        Order order =  orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));
        OrderStatus current = order.getOrderStatus();
        if (current == next) {
            return toDto(order);
        }
        if (!current.canMoveTo(next)) {
            throw new APIException("An order that is " + current + " can't be changed to " + next
                    + ". Allowed: " + current.nextStatuses());
        }

        if (next == OrderStatus.CANCELLED) {
            // Not shipped yet, so the goods are still here: put them back in stock.
            order.getOrderItems().forEach(item -> {
                Product product = item.getProduct();
                product.setQuantity((product.getQuantity() == null ? 0 : product.getQuantity()) + item.getQuantity());
            });
        }

        order.setOrderStatus(next);
        order.setStatusUpdatedAt(LocalDateTime.now());
        OrderDTO after = toDto(orderRepository.save(order));
        auditService.record("STATUS_CHANGE", AUDIT_TYPE, orderId, "Order " + orderId + ": " + current + " → " + next,
                Map.of("orderStatus", current.name()), Map.of("orderStatus", next.name()));
        return after;
    }

    private OrderDTO toDto(Order order) {
        OrderDTO dto = new OrderDTO();
        dto.setOrderId(order.getOrderId());
        dto.setEmail(order.getEmail());
        dto.setOrderDate(order.getOrderDate());
        dto.setTotalAmount(Money.of(order.getTotalAmount()));
        dto.setOrderStatus(order.getOrderStatus().name());
        dto.setNextStatuses(order.getOrderStatus().nextStatuses().stream().map(Enum::name).sorted().toList());
        dto.setStatusUpdatedAt(order.getStatusUpdatedAt());
        dto.setAddressId(order.getAddress() == null ? null : order.getAddress().getAddressId());
        if (order.getPayment() != null) {
            dto.setPayment(modelMapper.map(order.getPayment(), PaymentDTO.class));
        }
        dto.setOrderItems(order.getOrderItems().stream().map(item -> {
            OrderITemDTO itemDto = new OrderITemDTO();
            itemDto.setOrderItemId(item.getOrderItemId());
            itemDto.setQuantity(item.getQuantity());
            itemDto.setDiscount(item.getDiscount());
            itemDto.setOrderProductPrice(item.getOrderProductPrice());
            itemDto.setListPrice(item.getListPrice());
            itemDto.setPromotionName(item.getPromotion() == null ? null : item.getPromotion().getName());
            itemDto.setProduct(modelMapper.map(item.getProduct(), ProductDTO.class));
            return itemDto;
        }).toList());
        return dto;
    }
}
