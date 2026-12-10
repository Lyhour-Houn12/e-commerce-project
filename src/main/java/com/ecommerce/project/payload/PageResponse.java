package com.ecommerce.project.payload;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** A page of results in the same shape as the other list endpoints (pages count from 1). */
public record PageResponse<T>(List<T> content, int pageNumber, int pageSize,
                              long totalElements, int totalPages, boolean lastPage) {

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isLast());
    }
}
