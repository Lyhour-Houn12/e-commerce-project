package com.ecommerce.project.repository;

import com.ecommerce.project.entity.AbaTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AbaTransactionRepository extends JpaRepository<AbaTransaction, Long> {
    Optional<AbaTransaction> findByTranId(String tranId);
}
