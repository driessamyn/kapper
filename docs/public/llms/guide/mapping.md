# Object Mapping

Kapper provides automatic object mapping from SQL result sets to Kotlin data classes and Java records.
This guide covers how mapping works and how to customize it for complex scenarios.

## How Auto-Mapping Works

Kapper uses reflection to map database columns to constructor parameters by matching names:

```kotlin
data class User(
    val id: Long,           // Maps to "id" column
    val name: String,       // Maps to "name" column  
    val email: String?,     // Maps to "email" column (nullable)
    val createdAt: Instant  // Maps to "created_at" column (snake_case conversion)
)

// Auto-mapping in action
val users = connection.query<User>("SELECT id, name, email, created_at FROM users")
```

### Column Name Matching

Kapper automatically handles different naming conventions:

```kotlin
data class Product(
    val id: Long,           // Matches: "id"
    val productName: String, // Matches: "product_name", "productname", "PRODUCT_NAME"
    val categoryId: Long    // Matches: "category_id", "categoryid", "CATEGORY_ID"
)
```

## Type Mappings

### Primitive Types

The following scalar mappings run against SQLite in integration tests.

| SQLite column | Kotlin/JVM target | Notes |
| --- | --- | --- |
| INTEGER | `java.lang.Integer` |  |
| BIGINT | `java.lang.Long` |  |
| REAL | `java.lang.Double` |  |
| TEXT | `java.lang.String` |  |
| TEXT | `java.util.UUID` |  |
| TEXT | `java.time.Duration` |  |
| TEXT | `java.time.Period` |  |
| TEXT | `java.time.Year` |  |
| TEXT | `java.time.YearMonth` |  |
| TIME | `java.time.OffsetTime` |  |
| TIMESTAMP | `java.time.OffsetDateTime` |  |
| TEXT | `java.time.ZonedDateTime` |  |
| REAL | `java.math.BigInteger` | Integral values only. REAL can round large integers. Use exact storage when precision matters. |
| TEXT | `java.math.BigInteger` |  |
| BLOB | `byte[]` |  |

Common constructor targets include the following types.

```kotlin
data class DataTypes(
    // Numeric types
    val smallInt: Short,
    val integer: Int,
    val bigInt: Long,
    val decimal: BigDecimal,
    val real: Float,
    val double: Double,
    
    // String types
    val varchar: String,
    val char: String,
    val text: String,
    
    // Boolean type
    val active: Boolean,
    
    // Date/time types
    val date: LocalDate,
    val time: LocalTime,
    val timestamp: LocalDateTime,
    val timestampWithZone: Instant,
    val utcTimestamp: Instant,
    
    // Binary data
    val data: ByteArray
)
```

### Nullable Types

Mark properties as nullable to handle NULL database values:

```kotlin
data class User(
    val id: Long,                    // Required field
    val name: String,                // Required field
    val email: String? = null,       // Optional with default
    val age: Int? = null,            // Optional
    val lastLogin: Instant? = null   // Optional timestamp
)
```

### Enum Mappings

Kapper reads enum constant names case-insensitively from text columns and binds enum parameters
using their declared names. If the value is unknown, the mapping error names the column and lists
the valid constants.

See the [enum property snippet](https://driessamyn.github.io/kapper/llms/guide/snippets.md#enum-property).

### UUID Support

```kotlin
import java.util.UUID

data class Entity(
    val id: UUID,            // Automatically mapped from UUID columns
    val parentId: UUID?,     // Nullable UUID
    val externalId: String   // String representation of UUID
)
```

### Array Types

Kapper supports SQL array types for PostgreSQL and DuckDB:

```kotlin
data class UserPreferences(
    val id: Long,
    val tags: List<String>,           // String array
    val scores: List<Int>,            // Integer array
    val prices: List<BigDecimal>,     // Decimal array
    val ids: List<Long>,              // Long array
    val active: List<Boolean>,        // Boolean array
    val optionalTags: List<String>?   // Nullable array
)

val users = connection.query<UserPreferences>(
    "SELECT id, tags, scores, prices, ids, active, optional_tags FROM users"
)
```

**Supported element types:**
- PostgreSQL: Int, Long, Short, Float, Double, Boolean, String, BigDecimal, UUID
- DuckDB: Int, Long, Short, Float, Double, Boolean, String, BigDecimal

**Array parameter binding** (for queries):

```kotlin
val userIds = listOf(1L, 2L, 3L)

val users = connection.query<User>(
    "SELECT * FROM users WHERE id = ANY(:ids)",
    "ids" to userIds
)
```

**Limitations:**
- Collections of Kotlin value classes bind through their underlying type when the driver supports that array element type.
- Nested/multi-dimensional arrays are not supported
- Primitive Kotlin arrays (IntArray, LongArray) are not supported as parameters - use `List<Int>`, `List<Long>` instead
- Empty or all-null collections cannot be passed as parameters (the SQL element type cannot be inferred at runtime)
- Arrays with null elements are supported for reading and writing, as long as at least one element is non-null
- Null arrays map to null
- Other databases (MySQL, SQLite, Oracle, MSSQL) do not support arrays - passing a List parameter will throw KapperUnsupportedOperationException

### Additional types

Kapper can read an integral `REAL` result as `BigInteger`, but the database may have rounded large
integers before returning them. Use an exact numeric column with enough precision for stored values. It binds `OffsetDateTime` and `OffsetTime` as JDBC objects
and reads them from timezone-aware columns through the driver. SQLite uses ISO text for offset
types. Drivers may normalise offsets for timezone-aware columns.

Store `ZonedDateTime`, `Duration`, `Period`, `Year`, `YearMonth` and `kotlin.time.Instant` as ISO
text for round-trips. A timezone-aware SQL timestamp can also map to `ZonedDateTime` with the
offset the driver returns. Kapper supports both `java.util.UUID` and `kotlin.uuid.Uuid`.

Kotlin value classes use their underlying value for binding and mapping. An `Optional<T>` property
wraps the mapped value and becomes `Optional.empty()` for SQL NULL. An empty optional binds SQL NULL.

### Database-specific types

PostgreSQL `json` and `jsonb` read as strings. To bind a JSON string into a `jsonb` column, cast the
parameter in SQL, for example `CAST(:preferences AS jsonb)`. The `vector` type reads as `FloatArray`
or a `List<Float>` property.

See the [jsonb column snippet](https://driessamyn.github.io/kapper/llms/guide/snippets.md#jsonb-column).

### Custom converters

Use a `Converter<T>` to convert JDBC values to and from an application type.

```kotlin
import net.samyn.kapper.Converter
import net.samyn.kapper.Kapper

data class CustomerCode(val value: String)

val kapper = Kapper.createInstance()
kapper.converterRegistry.register(CustomerCode::class, object : Converter<CustomerCode> {
    override fun read(value: Any) = CustomerCode(value.toString())
    override fun write(value: CustomerCode) = value.value
})
```

Use the same `kapper` instance for queries and writes. Register with `Kapper.converterRegistry` to
use a converter with the `Connection` extensions. Pass `jdbcTypeName` to limit a converter's reads
to a database type such as a vendor-specific type exposed through `JDBCType.OTHER`. For unhandled
vendor types, the converter receives the driver's `ResultSet.getObject()` value. Use `unregister`
or `clear` to remove registrations.

### kotlinx-datetime

Add the optional module when your models use kotlinx-datetime.

```kotlin
dependencies {
    implementation("net.samyn:kapper-datetime:2.1.0")
}
```

Register the converters on the Kapper instance that runs your queries. Use `Kapper.instance`
for the `Connection` extension functions.

```kotlin
import net.samyn.kapper.Kapper
import net.samyn.kapper.datetime.registerKotlinxDateTimeConverters

Kapper.instance.converterRegistry.registerKotlinxDateTimeConverters()
```

| kotlinx-datetime type | SQL representation |
|---|---|
| `LocalDate` | `DATE` or ISO date text |
| `LocalTime` | `TIME` or ISO time text |
| `LocalDateTime` | `TIMESTAMP` or ISO date-time text |
| `DatePeriod` | ISO period text |
| `YearMonth` | ISO year and month text |
| `TimeZone` | Zone ID text |
| `FixedOffsetTimeZone`, `UtcOffset` | UTC offset text |

The local date and time converters bind through Kapper's JDBC temporal bindings. When storing
these values in text columns, use an explicit SQL cast if your database requires one. Kapper
supports `kotlin.time.Instant` directly.

## Strict mode

Create a strict instance with `Kapper.createInstance(strict = true)` and call its query and
execute methods. The `Connection` extensions use the default Kapper instance, which leaves
strict mode off.

A strict instance rejects unbound named SQL parameters. Automatic data class and record mapping
also rejects duplicate or unmatched column labels and missing columns that would use a Kotlin
constructor default. Custom mappers control their own column handling.

Avoid `:name`-shaped text in SQL comments. The current named-parameter scanner can interpret
it as a placeholder, and a strict instance will then reject the unbound name.

## Advanced Mapping Techniques

### Using Column Aliases

When column names don't match property names, use SQL aliases:

```kotlin
data class UserSummary(
    val id: Long,
    val fullName: String,    // Use alias to match this property
    val emailAddress: String // Use alias to match this property
)

val summaries = connection.query<UserSummary>("""
    SELECT 
        id,
        CONCAT(first_name, ' ', last_name) as full_name,
        email as email_address
    FROM users
""")
```

### Default Values

Properties with default values are used when columns are missing:

```kotlin
data class User(
    val id: Long,
    val name: String,
    val status: String = "ACTIVE",      // Default when column missing
    val createdAt: Instant = Instant.now(), // Default timestamp
    val settings: Map<String, String> = emptyMap() // Default collection
)
```

### Data Classes with Multiple Constructors

Primary constructor is used for mapping:

```kotlin
data class User(
    val id: Long,
    val name: String,
    val email: String
) {
    // Secondary constructors won't be used for mapping
    constructor(name: String, email: String) : this(0, name, email)
}
```

## Custom Mappers

For complex mapping scenarios, implement custom mappers:

### Simple Custom Mapper

```kotlin
// Custom type that needs special handling
data class Money(val amount: BigDecimal, val currency: String) {
    override fun toString() = "$amount $currency"
    
    companion object {
        fun parse(value: String): Money {
            val parts = value.split(" ")
            return Money(BigDecimal(parts[0]), parts[1])
        }
    }
}

// Register custom mapper
Kapper.mapperRegistry.registerIfAbsent<Money> { rs, _ ->
    Money.parse(requireNotNull(rs.getString("amount")) { "amount must not be NULL" })
}

data class Order(
    val id: Long,
    val amount: Money,
    val currency: String
)
```

Mappers can be defined as lambda functions as per above example, or, if preferred, using a self-contained, easily unit-testable, function:

```kotlin
class MoneyMapper : Mapper<Money> {
    override fun createInstance(
        resultSet: ResultSet,
        fields: Map<String, Field>,
    ): Money =
        Money.parse(requireNotNull(resultSet.getString("amount")) { "amount must not be NULL" })
}

Kapper.mapperRegistry.registerIfAbsent<Money>(MoneyMapper())
```

### Complex Object Mapper

Mappers can be used to map complex objects

```kotlin
data class Address(
    val street: String,
    val city: String,
    val zipCode: String,
    val country: String
)

data class User(
    val id: Long,
    val name: String,
    val address: Address  // Embedded object
)

// Custom mapper for embedded address
Kapper.mapperRegistry.registerIfAbsent<User> { rs, startIndex ->
    val address = Address(
        street = rs.getString("street"),
        city = rs.getString("city"),
        zipCode = rs.getString("zip_code"),
        country = rs.getString("country")
    )
    User(
        rs.getLong("id"),
        rs.getString("name"),
        address
    )
}
```

## Java Records Support

Kapper has excellent support for Java Records:

```java
public record User(
    Long id,
    String name, 
    String email,
    @Nullable Instant createdAt  // Nullable annotation supported
) {}

public record Product(
    Long id,
    String name,
    BigDecimal price
) {
    // Compact constructor for validation
    public Product {
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Price cannot be negative");
        }
    }
}
```

## Mapping Performance

### Mapper Caching

Kapper automatically caches mapper instances:

```kotlin
// First call creates and caches mapper
val users1 = connection.query<User>("SELECT * FROM users")

// Subsequent calls reuse cached mapper (faster)
val users2 = connection.query<User>("SELECT * FROM users WHERE active = true")
```

### Manual Mapping for Hot Paths

Kapper's auto-mapping is fast, but for maximum performance in critical paths, use manual mappers:

```kotlin
// Fastest: Manual row mapping, avoiding reflection
val users = connection.query("SELECT id, name, email FROM users") { rs, _ ->
    User(
        id = rs.getLong(1),      // By index is fastest
        name = rs.getString(2),
        email = rs.getString(3)
    )
}
```

## Next Steps

- Explore [Queries](https://driessamyn.github.io/kapper/llms/guide/queries.md) for advanced query patterns  
- See [Transactions](https://driessamyn.github.io/kapper/llms/guide/transactions.md) for managing database transactions
- Check [Performance Tuning](https://driessamyn.github.io/kapper/llms/guide/performance-tuning.md) for optimization tips
