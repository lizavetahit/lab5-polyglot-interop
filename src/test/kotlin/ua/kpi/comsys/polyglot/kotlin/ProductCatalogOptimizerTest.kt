package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.Collections
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.ProductBatchQuery

class ProductCatalogOptimizerTest {

    private val prices = mapOf(
        1L to BigDecimal("100.00"),
        2L to BigDecimal("250.50"),
        3L to BigDecimal("49.50"),
    )

    @Test
    fun `sums known prices and uses fallback for unknown products`() {
        ProductCatalogOptimizer(JavaProductRepository(prices)).use { optimizer ->
            val summary = runBlocking {
                optimizer.calculateBatchValue(
                    ProductBatchQuery(listOf(1L, 2L, 3L, 404L), "ELECTRONICS"),
                    BigDecimal("7.00"),
                )
            }

            assertEquals(4, summary.processedCount())
            assertEquals(BigDecimal("407.00"), summary.totalCatalogValue())
            assertEquals(listOf("ELECTRONICS"), summary.categories())
        }
    }

    @Test
    fun `empty batch produces zero summary`() {
        ProductCatalogOptimizer(JavaProductRepository(prices)).use { optimizer ->
            val summary = runBlocking {
                optimizer.calculateBatchValue(ProductBatchQuery(emptyList(), "ALL"), BigDecimal.ONE)
            }
            assertEquals(0, summary.processedCount())
            assertEquals(0, BigDecimal.ZERO.compareTo(summary.totalCatalogValue()))
        }
    }

    @Test
    fun `lookups run in parallel`() {
        val ids = (1L..20L).toList() // послідовно: 20 × (150..250 мс) ≥ 3 с
        ProductCatalogOptimizer(JavaProductRepository(prices)).use { optimizer ->
            val start = System.nanoTime()
            runBlocking { optimizer.calculateBatchValue(ProductBatchQuery(ids, "ALL"), BigDecimal.ONE) }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            assertTrue(elapsedMs < 1_500, "Expected parallel execution, took $elapsedMs ms")
        }
    }

    @Test
    fun `repository calls are executed on virtual threads`() {
        val virtualFlags = Collections.synchronizedList(mutableListOf<Boolean>())
        val recordingRepository = object : JavaProductRepository(prices) {
            override fun findBasePrice(productId: Long): BigDecimal? {
                virtualFlags += Thread.currentThread().isVirtual
                return super.findBasePrice(productId)
            }
        }
        ProductCatalogOptimizer(recordingRepository).use { optimizer ->
            optimizer.calculateBatchValueAsync(listOf(1L, 2L, 3L)).join()
        }
        assertEquals(listOf(true, true, true), virtualFlags.toList())
    }

    @Test
    fun `async facade uses default price TEN`() {
        ProductCatalogOptimizer.create(JavaProductRepository(prices)).use { optimizer ->
            val summary = optimizer.calculateBatchValueAsync(listOf(1L, 404L)).join()

            assertEquals(2, summary.processedCount())
            assertEquals(BigDecimal("110.00"), summary.totalCatalogValue())
            assertEquals(listOf(ProductCatalogOptimizer.DEFAULT_CATEGORY), summary.categories())
        }
    }

    @Test
    fun `async facade rejects negative default price synchronously`() {
        ProductCatalogOptimizer(JavaProductRepository(prices)).use { optimizer ->
            assertThrows(IllegalArgumentException::class.java) {
                optimizer.calculateBatchValueAsync(listOf(1L), BigDecimal("-0.01"))
            }
        }
    }

    @Test
    fun `repository failure completes future exceptionally`() {
        val failingRepository = object : JavaProductRepository(prices) {
            override fun findBasePrice(productId: Long): BigDecimal? =
                if (productId == 2L) throw IllegalStateException("DB is down") else super.findBasePrice(productId)
        }
        ProductCatalogOptimizer(failingRepository).use { optimizer ->
            val error = assertThrows(ExecutionException::class.java) {
                optimizer.calculateBatchValueAsync(listOf(1L, 2L, 3L)).get()
            }
            assertTrue(error.cause is IllegalStateException)

            // Збій одного виклику не ламає сервіс (SupervisorJob).
            assertEquals(1, optimizer.calculateBatchValueAsync(listOf(1L)).join().processedCount())
        }
    }

    @Test
    fun `extension function builds store header`() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>", JavaProductRepository().storeHeader())
    }
}
