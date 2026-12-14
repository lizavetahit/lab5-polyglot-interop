package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.future
import kotlinx.coroutines.runInterruptible
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.PricingSummary
import ua.kpi.comsys.polyglot.java.ProductBatchQuery

class ProductCatalogOptimizer(
    private val repository: JavaProductRepository,
) : AutoCloseable {

    private val loomDispatcher: ExecutorCoroutineDispatcher =
        Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

    private val facadeScope = CoroutineScope(SupervisorJob() + loomDispatcher + CoroutineName("catalog-optimizer"))

    suspend fun calculateBatchValue(
        query: ProductBatchQuery,
        defaultPrice: BigDecimal,
    ): PricingSummary = coroutineScope {
        val prices: List<BigDecimal> = query.productIds()
            .map { id ->
                async(loomDispatcher) {
                    runInterruptible { repository.findBasePrice(id) } ?: defaultPrice
                }
            }
            .awaitAll()

        val sum = prices.fold(BigDecimal.ZERO, BigDecimal::add)

        PricingSummary(prices.size, sum, listOf(query.categoryFilter()))
    }

    @JvmOverloads
    @Throws(IllegalArgumentException::class)
    fun calculateBatchValueAsync(
        productIds: List<Long>,
        defaultPrice: BigDecimal = BigDecimal.TEN,
    ): CompletableFuture<PricingSummary> {
        require(defaultPrice.signum() >= 0) { "Default price must not be negative: $defaultPrice" }
        val query = ProductBatchQuery(productIds, DEFAULT_CATEGORY)
        return facadeScope.future { calculateBatchValue(query, defaultPrice) }
    }

    override fun close() {
        facadeScope.cancel()
        loomDispatcher.close()
    }

    companion object {
        const val DEFAULT_CATEGORY: String = "ALL"

        @JvmStatic
        fun create(repository: JavaProductRepository): ProductCatalogOptimizer =
            ProductCatalogOptimizer(repository)
    }
}