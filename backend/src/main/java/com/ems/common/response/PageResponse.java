package com.ems.common.response;

import org.springframework.data.domain.Page;

import java.util.List;

/** Paged result DTO; never exposes JPA entities. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        String sort
) {

    public static <T> PageResponse<T> from(Page<T> page, String sort) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                sort
        );
    }
}
