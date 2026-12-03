package br.com.architecthero.commons.application;

import br.com.architecthero.commons.domain.exception.ValidationException;

/**
 * Parâmetros de paginação independentes de framework (sem acoplamento ao Spring Data).
 */
public record PageRequest(
        int page,
        int size,
        String sortBy,
        SortDirection direction
) {

    public enum SortDirection {
        ASC, DESC
    }

    public PageRequest {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "page must be >= 0");
        }
        if (size <= 0 || size > 100) {
            throw new ValidationException("INVALID_PAGE_SIZE", "size must be between 1 and 100");
        }
        sortBy = sortBy == null || sortBy.isBlank() ? "createdAt" : sortBy.trim();
        direction = direction == null ? SortDirection.ASC : direction;
    }

    public static PageRequest of(int page, int size) {
        return new PageRequest(page, size, "createdAt", SortDirection.ASC);
    }
}
