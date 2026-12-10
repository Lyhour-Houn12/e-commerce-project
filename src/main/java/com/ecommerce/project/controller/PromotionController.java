package com.ecommerce.project.controller;

import com.ecommerce.project.payload.PageResponse;
import com.ecommerce.project.payload.PromotionDTO;
import com.ecommerce.project.service.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PromotionController {
    private final PromotionService promotionService;

    /** Promotions running now (for a sale banner in the shop). */
    @GetMapping("/public/promotions")
    public ResponseEntity<List<PromotionDTO>> running() {
        return ResponseEntity.ok(promotionService.running());
    }

    /** Newest start date first. Pages count from 1. */
    @GetMapping("/admin/promotions")
    @PreAuthorize("hasAuthority('PROMOTION_READ')")
    public ResponseEntity<PageResponse<PromotionDTO>> list(@RequestParam(defaultValue = "1") Integer pageNumber,
                                                           @RequestParam(defaultValue = "20") Integer pageSize) {
        return ResponseEntity.ok(promotionService.list(pageNumber, pageSize));
    }

    @GetMapping("/admin/promotions/{promotionId}")
    @PreAuthorize("hasAuthority('PROMOTION_READ')")
    public ResponseEntity<PromotionDTO> get(@PathVariable Long promotionId) {
        return ResponseEntity.ok(promotionService.get(promotionId));
    }

    @PostMapping("/admin/promotions")
    @PreAuthorize("hasAuthority('PROMOTION_WRITE')")
    public ResponseEntity<PromotionDTO> create(@RequestBody PromotionDTO request) {
        return new ResponseEntity<>(promotionService.create(request), HttpStatus.CREATED);
    }

    @PutMapping("/admin/promotions/{promotionId}")
    @PreAuthorize("hasAuthority('PROMOTION_WRITE')")
    public ResponseEntity<PromotionDTO> update(@PathVariable Long promotionId, @RequestBody PromotionDTO request) {
        return ResponseEntity.ok(promotionService.update(promotionId, request));
    }

    /** Switch a promotion on (value=true) or off (value=false). */
    @PutMapping("/admin/promotions/{promotionId}/active")
    @PreAuthorize("hasAuthority('PROMOTION_WRITE')")
    public ResponseEntity<PromotionDTO> setActive(@PathVariable Long promotionId, @RequestParam("value") boolean active) {
        return ResponseEntity.ok(promotionService.setActive(promotionId, active));
    }

    @DeleteMapping("/admin/promotions/{promotionId}")
    @PreAuthorize("hasAuthority('PROMOTION_WRITE')")
    public ResponseEntity<Void> delete(@PathVariable Long promotionId) {
        promotionService.delete(promotionId);
        return ResponseEntity.noContent().build();
    }
}
