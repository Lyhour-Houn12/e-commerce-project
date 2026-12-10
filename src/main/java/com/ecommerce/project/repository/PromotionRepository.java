package com.ecommerce.project.repository;

import com.ecommerce.project.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @Query("""
           SELECT p FROM Promotion p
           WHERE p.active = true AND p.startsAt <= :now AND (p.endsAt IS NULL OR p.endsAt > :now)
           """)
    List<Promotion> findRunning(@Param("now") LocalDateTime now);

    @Query("SELECT COUNT(p) > 0 FROM Promotion p JOIN p.categoryIds c WHERE c = :categoryId")
    boolean usesCategory(@Param("categoryId") Long categoryId);
}
