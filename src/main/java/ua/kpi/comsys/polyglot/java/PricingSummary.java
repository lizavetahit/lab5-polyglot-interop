package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;


public record PricingSummary(
        int processedCount,
        BigDecimal totalCatalogValue,
        List<String> categories
) {
    public PricingSummary {
        Objects.requireNonNull(totalCatalogValue, "Total catalog value required");
        Objects.requireNonNull(categories, "Categories required");
        if (processedCount < 0) {
            throw new IllegalArgumentException("Processed count must not be negative");
        }
        categories = List.copyOf(categories);
    }
}
