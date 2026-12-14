package ua.kpi.comsys.polyglot.java;

import java.util.List;
import java.util.Objects;

public record ProductBatchQuery(
        List<Long> productIds,
        String categoryFilter
) {
    public ProductBatchQuery {
        Objects.requireNonNull(productIds, "Product IDs list required");
        Objects.requireNonNull(categoryFilter, "Category filter required");
        if (categoryFilter.isBlank()) {
            throw new IllegalArgumentException("Category filter must not be blank");
        }
        
        productIds = List.copyOf(productIds);
    }
}
