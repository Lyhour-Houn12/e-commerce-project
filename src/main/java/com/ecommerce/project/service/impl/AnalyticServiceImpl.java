package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.enumerated.OrderStatus;
import com.ecommerce.project.payload.AnalyticResponse;
import com.ecommerce.project.repository.OrderRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.service.AnalyticService;
import com.ecommerce.project.util.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AnalyticServiceImpl implements AnalyticService {
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    @Override
    public AnalyticResponse getAnalyticData() {
        AnalyticResponse response = new AnalyticResponse();
        response.setProductCount(String.valueOf(productRepository.countByActiveTrue()));
        response.setTotalOrder(String.valueOf(orderRepository.count()));
        response.setTotalRevenue(Money.of(orderRepository.sumTotalAmountExcluding(
                EnumSet.of(OrderStatus.CANCELLED, OrderStatus.REFUNDED))).toPlainString());
        return response;
    }
}
