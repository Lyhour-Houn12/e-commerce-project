package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Category;
import com.ecommerce.project.entity.Product;
import com.ecommerce.project.entity.Promotion;
import com.ecommerce.project.entity.enumerated.PromotionScope;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.PageResponse;
import com.ecommerce.project.payload.PromotionDTO;
import com.ecommerce.project.repository.CategoryRepository;
import com.ecommerce.project.repository.OrderItemRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.repository.PromotionRepository;
import com.ecommerce.project.service.AuditService;
import com.ecommerce.project.service.PricingService;
import com.ecommerce.project.service.PromotionService;
import com.ecommerce.project.util.Money;
import com.ecommerce.project.util.Pagination;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional
@RequiredArgsConstructor
public class PromotionServiceImpl implements PromotionService {
    private static final String AUDIT_TYPE = "PROMOTION";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PromotionRepository promotionRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final OrderItemRepository orderItemRepository;
    private final PricingService pricingService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PromotionDTO> list(Integer pageNumber, Integer pageSize) {
        Page<Promotion> page = promotionRepository.findAll(Pagination.fromOneBased(pageNumber, pageSize,
                Sort.by(Sort.Order.desc("startsAt"), Sort.Order.desc("promotionId"))));
        LocalDateTime now = LocalDateTime.now();
        return PageResponse.of(page, promotion -> toDto(promotion, now));
    }

    @Override
    @Transactional(readOnly = true)
    public PromotionDTO get(Long promotionId) {
        return toDto(find(promotionId), LocalDateTime.now());
    }

    @Override
    public PromotionDTO create(PromotionDTO request) {
        Promotion promotion = new Promotion();
        LocalDateTime now = LocalDateTime.now();
        promotion.setCreatedAt(now);
        promotion.setActive(request.getActive() == null || request.getActive());
        apply(promotion, request, now);
        PromotionDTO saved = toDto(promotionRepository.save(promotion), now);
        auditService.record("CREATE", AUDIT_TYPE, saved.getPromotionId(),
                "Created promotion " + saved.getName() + " (" + saved.getDiscountPercent() + "% off)", null, saved);
        return saved;
    }

    @Override
    public PromotionDTO update(Long promotionId, PromotionDTO request) {
        Promotion promotion = find(promotionId);
        LocalDateTime now = LocalDateTime.now();
        PromotionDTO before = toDto(promotion, now);
        if (request.getActive() != null) {
            promotion.setActive(request.getActive());
        }
        apply(promotion, request, now);
        PromotionDTO after = toDto(promotionRepository.save(promotion), now);
        auditService.record("UPDATE", AUDIT_TYPE, promotionId, "Updated promotion " + after.getName(), before, after);
        return after;
    }

    @Override
    public PromotionDTO setActive(Long promotionId, boolean active) {
        Promotion promotion = find(promotionId);
        LocalDateTime now = LocalDateTime.now();
        if (promotion.isActive() == active) {
            return toDto(promotion, now);
        }
        PromotionDTO before = toDto(promotion, now);
        promotion.setActive(active);
        promotion.setUpdatedAt(now);
        PromotionDTO after = toDto(promotionRepository.save(promotion), now);
        auditService.record(active ? "ACTIVATE" : "DEACTIVATE", AUDIT_TYPE, promotionId,
                (active ? "Switched on " : "Switched off ") + promotion.getName(), before, after);
        return after;
    }

    @Override
    public void delete(Long promotionId) {
        Promotion promotion = find(promotionId);
        long used = orderItemRepository.countByPromotion_PromotionId(promotionId);
        if (used > 0) {
            throw new APIException("Promotion " + promotion.getName() + " was used in " + used
                    + " order line(s) and is kept for your records. Switch it off instead.");
        }
        PromotionDTO before = toDto(promotion, LocalDateTime.now());
        promotionRepository.delete(promotion);
        auditService.record("DELETE", AUDIT_TYPE, promotionId, "Deleted promotion " + before.getName(), before, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PromotionDTO> running() {
        LocalDateTime now = LocalDateTime.now();
        return pricingService.snapshot().running().stream()
                .sorted(Comparator.comparing(Promotion::getDiscountPercent).reversed())
                .map(promotion -> toDto(promotion, now))
                .toList();
    }

    // ---------- helpers ----------

    private void apply(Promotion promotion, PromotionDTO request, LocalDateTime now) {
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty() || name.length() > 100) {
            throw new APIException("Promotion name is required (at most 100 characters)");
        }
        BigDecimal percent = request.getDiscountPercent();
        if (percent == null || percent.signum() <= 0 || percent.compareTo(HUNDRED) > 0) {
            throw new APIException("Discount must be more than 0% and at most 100%");
        }
        PromotionScope scope;
        try {
            scope = PromotionScope.valueOf(request.getScope() == null ? "" : request.getScope().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new APIException("Scope must be ALL, CATEGORY or PRODUCTS");
        }

        LocalDateTime startsAt = request.getStartsAt() != null ? request.getStartsAt()
                : promotion.getStartsAt() != null ? promotion.getStartsAt() : now;
        LocalDateTime endsAt = request.getEndsAt();
        if (endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new APIException("The end date must be after the start date");
        }

        Set<Long> categoryIds = new HashSet<>();
        Set<Long> productIds = new HashSet<>();
        if (scope == PromotionScope.CATEGORY) {
            categoryIds.addAll(nonNull(request.getCategoryIds()));
            if (categoryIds.isEmpty()) {
                throw new APIException("Choose at least one category");
            }
            if (categoryRepository.findAllById(categoryIds).size() != categoryIds.size()) {
                throw new APIException("One or more categories do not exist");
            }
        } else if (scope == PromotionScope.PRODUCTS) {
            productIds.addAll(nonNull(request.getProductIds()));
            if (productIds.isEmpty()) {
                throw new APIException("Choose at least one product");
            }
            if (productRepository.findAllById(productIds).size() != productIds.size()) {
                throw new APIException("One or more products do not exist");
            }
        }

        promotion.setName(name);
        promotion.setDescription(request.getDescription() == null || request.getDescription().isBlank()
                ? null : request.getDescription().trim());
        promotion.setDiscountPercent(Money.of(percent));
        promotion.setScope(scope);
        promotion.setStartsAt(startsAt);
        promotion.setEndsAt(endsAt);
        promotion.getCategoryIds().clear();
        promotion.getCategoryIds().addAll(categoryIds);
        promotion.getProductIds().clear();
        promotion.getProductIds().addAll(productIds);
        promotion.setUpdatedAt(now);
    }

    private static Set<Long> nonNull(Set<Long> ids) {
        Set<Long> result = new HashSet<>();
        if (ids != null) {
            ids.stream().filter(id -> id != null).forEach(result::add);
        }
        return result;
    }

    private Promotion find(Long promotionId) {
        return promotionRepository.findById(promotionId)
                .orElseThrow(() -> new ResourceNotFoundException("Promotion", "promotionId", promotionId));
    }

    private PromotionDTO toDto(Promotion promotion, LocalDateTime now) {
        PromotionDTO dto = new PromotionDTO();
        dto.setPromotionId(promotion.getPromotionId());
        dto.setName(promotion.getName());
        dto.setDescription(promotion.getDescription());
        dto.setDiscountPercent(promotion.getDiscountPercent());
        dto.setScope(promotion.getScope().name());
        dto.setCategoryIds(new HashSet<>(promotion.getCategoryIds()));
        dto.setProductIds(new HashSet<>(promotion.getProductIds()));
        dto.setStartsAt(promotion.getStartsAt());
        dto.setEndsAt(promotion.getEndsAt());
        dto.setActive(promotion.isActive());
        dto.setStatus(statusOf(promotion, now));
        dto.setCategories(categoryRepository.findAllById(promotion.getCategoryIds()).stream()
                .sorted(Comparator.comparing(Category::getCategoryName))
                .map(c -> new PromotionDTO.Target(c.getCategoryId(), c.getCategoryName())).toList());
        dto.setProducts(productRepository.findAllById(promotion.getProductIds()).stream()
                .sorted(Comparator.comparing(Product::getProductName))
                .map(p -> new PromotionDTO.Target(p.getProductId(), p.getProductName())).toList());
        dto.setOrderLines(promotion.getPromotionId() == null ? 0
                : orderItemRepository.countByPromotion_PromotionId(promotion.getPromotionId()));
        dto.setCreatedAt(promotion.getCreatedAt());
        dto.setUpdatedAt(promotion.getUpdatedAt());
        return dto;
    }

    static String statusOf(Promotion promotion, LocalDateTime now) {
        if (!promotion.isActive()) {
            return "OFF";
        }
        if (now.isBefore(promotion.getStartsAt())) {
            return "SCHEDULED";
        }
        if (promotion.getEndsAt() != null && !now.isBefore(promotion.getEndsAt())) {
            return "ENDED";
        }
        return "RUNNING";
    }
}
