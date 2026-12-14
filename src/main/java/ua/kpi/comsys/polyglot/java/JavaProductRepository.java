package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;


public class JavaProductRepository {

    static final int MIN_DELAY_MS = 150;
    static final int MAX_DELAY_MS = 250;

    private final Map<Long, BigDecimal> basePrices;

    public JavaProductRepository() {
        this(Map.of(
                1L, new BigDecimal("199.99"),
                2L, new BigDecimal("49.50"),
                3L, new BigDecimal("1299.00"),
                4L, new BigDecimal("15.75"),
                5L, new BigDecimal("349.90"),
                6L, new BigDecimal("89.00"),
                7L, new BigDecimal("2499.99"),
                8L, new BigDecimal("5.25"),
                9L, new BigDecimal("749.00"),
                10L, new BigDecimal("120.00")
        ));
    }

    
    public JavaProductRepository(Map<Long, BigDecimal> basePrices) {
        this.basePrices = Map.copyOf(basePrices);
    }

   
    public @Nullable BigDecimal findBasePrice(long productId) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(MIN_DELAY_MS, MAX_DELAY_MS + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Price lookup for product " + productId + " was interrupted", e);
        }
        return basePrices.get(productId);
    }

   
    public String getStoreLocation() {
        return "KPI-COMSYS-MAIN";
    }
}
