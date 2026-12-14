package ua.kpi.comsys.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;


public class HybridApp {

    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");

        
        var repo = new JavaProductRepository();

        
        String badge = ProductRepositoryExtensionsKt.storeHeader(repo);
        System.out.println("Extension Result: " + badge);

        
        try (var service = ProductCatalogOptimizer.create(repo)) {

            
            List<Long> productIds = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 404L, 405L);
            long start = System.nanoTime();
            CompletableFuture<PricingSummary> future = service.calculateBatchValueAsync(productIds);
            var result = future.join();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            System.out.println("Processed result; " + result);
            System.out.printf("Parallel lookup of %d products took %d ms (sequentially it would be ~%d ms)%n",
                    productIds.size(), elapsedMs, productIds.size() * 200);

            
            var custom = service.calculateBatchValueAsync(List.of(1L, 999L), new BigDecimal("100.00")).join();
            System.out.println("Processed result (defaultPrice = 100.00); " + custom);

            
            try {
                service.calculateBatchValueAsync(productIds, new BigDecimal("-1"));
            } catch (IllegalArgumentException e) {
                System.out.println("Validation error handled in Java: " + e.getMessage());
            }
        }
    }
}
