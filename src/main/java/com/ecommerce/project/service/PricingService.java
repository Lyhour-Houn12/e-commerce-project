package com.ecommerce.project.service;

import com.ecommerce.project.entity.Product;
import com.ecommerce.project.entity.Promotion;
import com.ecommerce.project.entity.enumerated.PromotionScope;
import com.ecommerce.project.repository.PromotionRepository;
import com.ecommerce.project.util.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Decides what a customer pays for a product right now.
 *
 * Rule: a product's own discount and the running promotions never stack; the customer gets
 * the single highest discount. On a tie the product's own discount is used.
 */
@Service
@RequiredArgsConstructor
public class PricingService {
    private final PromotionRepository promotionRepository;

    /**
     * @param listPrice       the product's full price
     * @param unitPrice       what the customer pays for one
     * @param discountPercent the discount that produced unitPrice
     * @param promotion       the promotion behind it, or null for the product's own discount
     */
    public record Price(BigDecimal listPrice, BigDecimal unitPrice, BigDecimal discountPercent, Promotion promotion) {}

    /** The promotions running at one moment. Take one per request and price many products with it. */
    public static final class Snapshot {
        private final List<Promotion> running;

        Snapshot(List<Promotion> running) {
            this.running = running;
        }

        public Price priceOf(Product product) {
            BigDecimal listPrice = Money.of(product.getPrice());
            BigDecimal ownDiscount = Money.of(product.getDiscount());
            Promotion best = running.stream()
                    .filter(promotion -> appliesTo(promotion, product))
                    .max(Comparator.comparing(Promotion::getDiscountPercent))
                    .orElse(null);

            if (best != null && best.getDiscountPercent().compareTo(ownDiscount) > 0) {
                return new Price(listPrice, Money.discounted(listPrice, best.getDiscountPercent()),
                        Money.of(best.getDiscountPercent()), best);
            }
            return new Price(listPrice, Money.discounted(listPrice, ownDiscount), ownDiscount, null);
        }

        public List<Promotion> running() {
            return running;
        }

        private static boolean appliesTo(Promotion promotion, Product product) {
            PromotionScope scope = promotion.getScope();
            if (scope == PromotionScope.ALL) {
                return true;
            }
            if (scope == PromotionScope.CATEGORY) {
                return product.getCategory() != null
                        && promotion.getCategoryIds().contains(product.getCategory().getCategoryId());
            }
            return promotion.getProductIds().contains(product.getProductId());
        }
    }

    @Transactional(readOnly = true)
    public Snapshot snapshot() {
        return new Snapshot(promotionRepository.findRunning(LocalDateTime.now()));
    }

    @Transactional(readOnly = true)
    public Price priceOf(Product product) {
        return snapshot().priceOf(product);
    }
}
