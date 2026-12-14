package ua.kpi.comsys.polyglot.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;


class JavaInteropTest {

    @Test
    void queryRequiresNonNullArguments() {
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(null, "ALL"));
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(List.of(1L), null));
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(Arrays.asList(1L, null), "ALL"));
        assertThrows(IllegalArgumentException.class, () -> new ProductBatchQuery(List.of(1L), "  "));
    }

    @Test
    void queryMakesDefensiveCopy() {
        List<Long> ids = new ArrayList<>(List.of(1L, 2L));
        ProductBatchQuery query = new ProductBatchQuery(ids, "ALL");
        ids.add(3L);
        assertEquals(List.of(1L, 2L), query.productIds());
        assertThrows(UnsupportedOperationException.class, () -> query.productIds().add(4L));
    }

    @Test
    void repositoryReturnsNullForUnknownProduct() {
        JavaProductRepository repository = new JavaProductRepository();
        assertNotNull(repository.findBasePrice(1L));
        assertNull(repository.findBasePrice(404L));
    }

    @Test
    void kotlinExtensionIsStaticMethodOfKtClass() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>",
                ProductRepositoryExtensionsKt.storeHeader(new JavaProductRepository()));
    }

    @Test
    void kotlinFacadeIsCallableIdiomaticallyFromJava() {
        // @JvmStatic: без .Companion; @JvmOverloads: без параметра defaultPrice.
        try (ProductCatalogOptimizer service = ProductCatalogOptimizer.create(new JavaProductRepository())) {
            PricingSummary summary = service.calculateBatchValueAsync(List.of(1L, 404L)).join();
            assertEquals(2, summary.processedCount());
            assertEquals(new BigDecimal("209.99"), summary.totalCatalogValue());

            assertThrows(IllegalArgumentException.class,
                    () -> service.calculateBatchValueAsync(List.of(1L), new BigDecimal("-1")));
        }
    }
}
