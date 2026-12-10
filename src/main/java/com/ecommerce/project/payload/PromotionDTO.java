package com.ecommerce.project.payload;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A promotion, as sent by the admin form and returned by the API. */
@Data
@NoArgsConstructor
public class PromotionDTO {
    /** A category or product a promotion applies to. */
    public record Target(Long id, String name) {}

    private Long promotionId;
    private String name;
    private String description;
    /** Percent off: more than 0, at most 100. */
    private BigDecimal discountPercent;
    /** ALL, CATEGORY or PRODUCTS. */
    private String scope;
    /** For scope CATEGORY. */
    private Set<Long> categoryIds = new HashSet<>();
    /** For scope PRODUCTS. */
    private Set<Long> productIds = new HashSet<>();
    /** Optional on create (defaults to now). Server local time, e.g. 2026-12-24T00:00. */
    private LocalDateTime startsAt;
    /** Optional: no end date means it runs until switched off. */
    private LocalDateTime endsAt;
    private Boolean active;

    // ---- read-only ----
    /** SCHEDULED, RUNNING, ENDED or OFF. */
    private String status;
    private List<Target> categories = new ArrayList<>();
    private List<Target> products = new ArrayList<>();
    /** How many order lines were sold under this promotion. */
    private long orderLines;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
