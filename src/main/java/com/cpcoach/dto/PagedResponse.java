package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Compact paginated wrapper. Avoids Spring's PageImpl direct serialization
 * which embeds verbose internal fields (pageable, sort, etc.) and triggers
 * a deprecation warning in recent Spring Boot.
 */
@Data
@Builder
public class PagedResponse<T> {
    private List<T> content;
    private int     page;
    private int     size;
    private long    totalElements;
    private int     totalPages;
    private boolean last;

    public static <T> PagedResponse<T> from(Page<T> page) {
        return PagedResponse.<T>builder()
                .content(page.getContent())
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }
}
