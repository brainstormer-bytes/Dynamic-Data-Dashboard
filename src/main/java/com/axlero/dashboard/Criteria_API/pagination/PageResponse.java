package com.axlero.dashboard.Criteria_API.pagination;

import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.List;

/** Contract: openapi WorkspacePage / DashboardPage (content, page, size, totalElements, totalPages). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    /** page >= 0 and 1 <= size <= 100, otherwise 400 VALIDATION_FAILED with a fieldError per bad parameter. */
    public static PageRequest pageRequest(int page, int size) {
        List<ErrorResponse.FieldError> problems = new ArrayList<>();
        if (page < 0) {
            problems.add(new ErrorResponse.FieldError("page", "page must be 0 or greater"));
        }
        if (size < 1 || size > MAX_SIZE) {
            problems.add(new ErrorResponse.FieldError("size", "size must be between 1 and " + MAX_SIZE));
        }
        if (!problems.isEmpty()) {
            throw ApiException.validationFailed(problems);
        }
        return PageRequest.of(page, size);
    }
}
