package com.ecommerce.project.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Builds Pageable objects from client query parameters without letting bad input
 * (page 0 or below, huge page sizes) turn into a 500 or an expensive query.
 */
public final class Pagination {
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 100;

    private Pagination() {
    }

    /** For endpoints where the client counts pages from 1. */
    public static Pageable fromOneBased(Integer pageNumber, Integer pageSize, Sort sort) {
        int page = pageNumber == null ? 0 : Math.max(pageNumber - 1, 0);
        return PageRequest.of(page, clampSize(pageSize), sort);
    }

    /** For endpoints where the client counts pages from 0. */
    public static Pageable fromZeroBased(Integer pageNumber, Integer pageSize, Sort sort) {
        int page = pageNumber == null ? 0 : Math.max(pageNumber, 0);
        return PageRequest.of(page, clampSize(pageSize), sort);
    }

    public static Sort sort(String sortBy, String sortDir) {
        Sort sort = Sort.by(sortBy);
        return "desc".equalsIgnoreCase(sortDir) ? sort.descending() : sort.ascending();
    }

    private static int clampSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
