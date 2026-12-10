package com.ecommerce.project.service;

import com.ecommerce.project.payload.OrderDTO;
import com.ecommerce.project.payload.OrderResponse;

public interface OrderService {

    OrderDTO placeOrder(String emailId, Long addressId, String paymentMethod, String pgName, String pgResponseMessage, String pgPaymentId, String pgStatus);

    OrderResponse getAllOrders(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder);

    /**
     * Moves an order to a new status. Only the transitions in OrderStatus are allowed;
     * cancelling puts the items back in stock.
     */
    OrderDTO updateOrderStatus(Long orderId, String status);
}
