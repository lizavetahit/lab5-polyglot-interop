# Лабораторна робота №5 — Двосторонній інтероп Java 25 LTS ↔ Kotlin

**Дисципліна:** Технології розробки на платформі Java
**Тема:** Двосторонній бінарний та синтаксичний інтероп між мовами Java 25 LTS та Kotlin.

## Розрахунок варіанта

```
N = 14 (номер залікової книжки)
V = N mod 3 = 14 mod 3 = 2
```

**Варіант V = 2 — Оптимізатор динамічного каталогу та цінових стратегій.**

## Опис проєкту

Двошаровий мультимовний модуль:

| Шар | Мова | Пакет | Вміст |
|---|---|---|---|
| Дані | Java 25 | `ua.kpi.comsys.polyglot.java` | `ProductBatchQuery`, `PricingSummary` (records), `JavaProductRepository`, `package-info.java` з `@NullMarked` |
| Сервіс | Kotlin | `ua.kpi.comsys.polyglot.kotlin` | `ProductCatalogOptimizer` (корутини на віртуальних потоках), extension `storeHeader()` |
| Клієнт | Java 25 | `ua.kpi.comsys.java` | `HybridApp` — демонстрація інтеропу |

```
src/main/java/ua/kpi/comsys/polyglot/java/
    package-info.java            @NullMarked (JSpecify)
    ProductBatchQuery.java       record + компактний конструктор валідації
    PricingSummary.java          record + компактний конструктор валідації
    JavaProductRepository.java   @Nullable findBasePrice(), затримка 150–250 мс
src/main/kotlin/ua/kpi/comsys/polyglot/kotlin/
    ProductRepositoryExtensions.kt   fun JavaProductRepository.storeHeader()
    ProductCatalogOptimizer.kt       coroutineScope + async(loomDispatcher) + awaitAll()
src/main/java/ua/kpi/comsys/java/
    HybridApp.java               точка входу (mainClass)
src/test/...                     JUnit-тести (Kotlin і Java)
```

### 1. Моделі даних і контракт null-safety (Java)

* `ProductBatchQuery` і `PricingSummary` — незмінні `record`. Компактні конструктори перевіряють
  аргументи: `Objects.requireNonNull`, порожня категорія дає `IllegalArgumentException`. Списки
  копіюються через `List.copyOf`, тож запит не можна змінити ззовні, а `null`-елементи відхиляються.
* Для пакета задано `@NullMarked` (JSpecify), тому всі типи за замовчуванням non-null.
  `JavaProductRepository.findBasePrice(long)` явно позначено як `@Nullable BigDecimal`:
  для невідомого товару він повертає `null`.
* Kotlin читає анотації JSpecify. У `build.gradle.kts` увімкнено `-Xjspecify-annotations=strict`,
  тому порушення контракту є **помилкою компіляції**, а не попередженням:

| Java-сигнатура | Тип у Kotlin |
|---|---|
| `@Nullable BigDecimal findBasePrice(long)` | `BigDecimal?` |
| `String getStoreLocation()` (у `@NullMarked`-пакеті) | `String` |
| `List<Long> productIds()` | `List<Long>` |

### 2. Паралельні корутини на віртуальних потоках (Kotlin)

```kotlin
private val loomDispatcher: ExecutorCoroutineDispatcher =
    Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

suspend fun calculateBatchValue(query: ProductBatchQuery, defaultPrice: BigDecimal): PricingSummary =
    coroutineScope {
        val prices: List<BigDecimal> = query.productIds()
            .map { id ->
                async(loomDispatcher) {
                    runInterruptible { repository.findBasePrice(id) } ?: defaultPrice   // Elvis
                }
            }
            .awaitAll()
        val sum = prices.fold(BigDecimal.ZERO, BigDecimal::add)
        PricingSummary(prices.size, sum, listOf(query.categoryFilter()))
    }
```

* Кожен товар обробляється в окремій корутині `async` на `loomDispatcher`. Блокуючий
  `Thread.sleep` у репозиторії займає дешевий віртуальний потік, а не потік ОС.
* `runInterruptible` перериває блокуючий виклик, якщо корутину скасовано.
* `null` від репозиторію замінюється на `defaultPrice` оператором Елвіса `?:`.

**Перевірка null-safety:** якщо прибрати `?: defaultPrice`, Kotlin-модуль не скомпілюється:

```
ProductCatalogOptimizer.kt:47:40: error: initializer type mismatch:
  expected 'kotlin.collections.List<java.math.BigDecimal>',
  actual 'kotlin.collections.List<@Nullable() java.math.BigDecimal?>'.
```

### 3. Java-friendly ABI

| Механізм | Kotlin | Виклик з Java |
|---|---|---|
| `@JvmStatic` у `companion object` | `fun create(repository)` | `ProductCatalogOptimizer.create(repo)` (без `.Companion`) |
| `@JvmOverloads` | `calculateBatchValueAsync(productIds, defaultPrice = BigDecimal.TEN)` | `service.calculateBatchValueAsync(ids)` та `service.calculateBatchValueAsync(ids, price)` |
| `@Throws(IllegalArgumentException::class)` | у фасаді | `throws IllegalArgumentException` у сигнатурі байткоду |
| `CompletableFuture` | `facadeScope.future { … }` (`kotlinx-coroutines-jdk8` / `kotlinx.coroutines.future`) | `future.join()` |
| Extension → `*Kt` | `fun JavaProductRepository.storeHeader()` | `ProductRepositoryExtensionsKt.storeHeader(repo)` |
| `const val` | `DEFAULT_CATEGORY` | `ProductCatalogOptimizer.DEFAULT_CATEGORY` |

Фасад перевіряє `defaultPrice` і створює `ProductBatchQuery` **синхронно**, ще до запуску корутини.
Тому `IllegalArgumentException` викидається одразу в потоці Java-клієнта, а не загортається у future.
`ProductCatalogOptimizer` реалізує `AutoCloseable`: `close()` скасовує scope й зупиняє executor
віртуальних потоків, тож у Java його зручно використовувати в `try-with-resources`.

Згенерований ABI (`javap`):

```
public static final ProductCatalogOptimizer create(JavaProductRepository);
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>, BigDecimal) throws IllegalArgumentException;
public final CompletableFuture<PricingSummary> calculateBatchValueAsync(List<Long>) throws IllegalArgumentException;
public final class ProductRepositoryExtensionsKt {
  public static final String storeHeader(JavaProductRepository);
}
```

### 4. Конфігурація Gradle

* Плагіни: `java`, `application`, `kotlin("jvm")` (через version catalog: `alias(libs.plugins.kotlin.jvm)`).
* JDK Toolchain 25 для Java і Kotlin; `jvmTarget = JvmTarget.JVM_25`; `options.release = 25`.
* Залежності (`gradle/libs.versions.toml`): `org.jspecify:jspecify`, `kotlinx-coroutines-core`,
  `kotlinx-coroutines-jdk8`, JUnit Jupiter.
* `application.mainClass = "ua.kpi.comsys.java.HybridApp"`.
* Плагін `foojay-resolver-convention` у `settings.gradle.kts` сам завантажить JDK 25, якщо його немає.

## Запуск

Потрібен JDK 17+ для запуску Gradle (JDK 25 для компіляції підтягнеться через toolchain).

```bash
./gradlew build            # компіляція Java + Kotlin і всі тести
./gradlew test             # лише тести
./gradlew run              # запуск HybridApp
./gradlew verifyBytecode   # перевірка major version 69 для всіх Kotlin-класів
```

Ручна перевірка версії байткоду :

```bash
javap -v build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | grep "major version"
# major version: 69
```

### Приклад виводу `./gradlew run`

```
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: << STORE: KPI-COMSYS-MAIN >>
Processed result; PricingSummary[processedCount=12, totalCatalogValue=5397.38, categories=[ALL]]
Parallel lookup of 12 products took 311 ms (sequentially it would be ~2400 ms)
Processed result (defaultPrice = 100.00); PricingSummary[processedCount=2, totalCatalogValue=299.99, categories=[ALL]]
Validation error handled in Java: Default price must not be negative: -1
```

Товари 1–10 мають відомі ціни (5377.38 у сумі). Товари 404 і 405 невідомі, тому для них
використано `defaultPrice = 10`: 5377.38 + 2 × 10 = 5397.38. 12 запитів по 150–250 мс
виконуються паралельно приблизно за 0.3 с.

## Тести

| Клас | Що перевіряє |
|---|---|
| `ProductCatalogOptimizerTest` (Kotlin) | сума цін + fallback для `null`; порожній батч; паралельність (20 запитів < 1.5 с); виконання на віртуальних потоках (`Thread.isVirtual`); значення за замовчуванням `TEN`; синхронний `IllegalArgumentException`; збій репозиторію → `ExecutionException`, сервіс працює далі; extension-функція |
| `JavaInteropTest` (Java) | валідація records; захисна копія списку; `null` для невідомого товару; виклик `*Kt`; виклик фасаду з Java без `.Companion` і без `defaultPrice` |
