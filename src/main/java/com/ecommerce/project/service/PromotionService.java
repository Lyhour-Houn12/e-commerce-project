package com.ecommerce.project.service;

import com.ecommerce.project.payload.PageResponse;
import com.ecommerce.project.payload.PromotionDTO;

import java.util.List;

public interface PromotionService {
    PageResponse<PromotionDTO> list(Integer pageNumber, Integer pageSize);

    PromotionDTO get(Long promotionId);

    PromotionDTO create(PromotionDTO request);

    PromotionDTO update(Long promotionId, PromotionDTO request);

    PromotionDTO setActive(Long promotionId, boolean active);

    /** Only a promotion that was never used in an order can be deleted; otherwise switch it off. */
    void delete(Long promotionId);

    /** Promotions running right now, for the shop (e.g. a sale banner). */
    List<PromotionDTO> running();
}
