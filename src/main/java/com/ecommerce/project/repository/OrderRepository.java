package com.ecommerce.project.repository;

import com.ecommerce.project.entity.Order;
import com.ecommerce.project.entity.enumerated.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;

public interface OrderRepository extends JpaRepository<Order, Long> {

    /** Revenue from orders that weren't cancelled or refunded. */
    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.orderStatus NOT IN :excluded")
    BigDecimal sumTotalAmountExcluding(@Param("excluded") Collection<OrderStatus> excluded);
}
