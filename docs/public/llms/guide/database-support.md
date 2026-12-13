# Database Support

Kapper extends the standard JDBC `Connection` API. Compatibility depends on the driver and how
Kapper maps that driver’s parameters and result types. The tiers below describe the databases we test.

## Support Tiers

Every database we know about falls into one of three tiers:

| Tier | Meaning |
|------|---------|
| **1 — Tested** | The full integration test suite runs against the database in CI on pushes to `main` and pull requests targeting `main` or `feature/*`. |
| **2 — Compatibility** | The same suite runs against the database daily, on manual dispatch, and on pull requests targeting `main` or `feature/*` and labelled `run-compat-tests`. |
| **3 — Untested** | We run no tests against the database. Driver capabilities and Kapper’s resolved database flavour can both affect behaviour. |

### Tier 1 — Tested in CI

| Database | How it is tested |
|----------|------------------|
| PostgreSQL | Testcontainers container, `./gradlew integrationTest -Ddb=POSTGRESQL` |
| MySQL | Testcontainers container, `-Ddb=MYSQL` |
| SQLite | In-process, no container, `-Ddb=SQLITE` |
| MS SQL Server | Testcontainers container, `-Ddb=MSSQLSERVER` |
| Oracle | Testcontainers container, `-Ddb=ORACLE` |
| DuckDB | In-process, no container, `-Ddb=DUCKDB` |

### Tier 2 — Compatibility tested

| Database | Flavour it resolves to |
|----------|------------------------|
| MariaDB | MySQL |
| TiDB | MySQL |
| StarRocks | MySQL |
| CockroachDB | PostgreSQL |
| YugabyteDB | PostgreSQL |
| Firebird | `FIREBIRD` (dedicated flavour) |

Databases in this tier may share a flavour or have a dedicated flavour, as Firebird does.

### Tier 3 — Untested

Any other JDBC database. We make no claim about databases in this tier. For example, ClickHouse has
a compatibility branch in the repository, but it is not merged and not tested, so it belongs here.

If you use Kapper with a tier 3 database and it works, please
[open an issue](https://github.com/driessamyn/kapper/issues) so maintainers can evaluate it for compatibility testing.

## Connection Setup

Kapper uses a standard `DataSource`, which can be provided by any connection-pooling library.
Here are some examples using the Hikari connection pool:

### PostgreSQL
```kotlin
val dataSource = HikariDataSource().apply {
    jdbcUrl = "jdbc:postgresql://localhost:5432/mydb"
    username = "user"
    password = "password"
}
```

### MySQL
```kotlin
val dataSource = HikariDataSource().apply {
    jdbcUrl = "jdbc:mysql://localhost:3306/mydb"
    username = "user"
    password = "password"
}
```

### SQLite
```kotlin
val dataSource = HikariDataSource().apply {
    jdbcUrl = "jdbc:sqlite:mydb.db"
}
```

## Type Mapping

Kapper automatically handles type conversion between many SQL and JVM/Kotlin types.
When a type is not supported, it can be supported through [custom mappers](https://driessamyn.github.io/kapper/llms/guide/mapping.md).

### Array Support

Array types are supported on a per-database basis:

**PostgreSQL and DuckDB:**
- Bind `List<T>` parameters with at least one non-null element so Kapper can infer the SQL element type.
- Supported element types: Int, Long, Short, Float, Double, Boolean, String, BigDecimal
- PostgreSQL also supports UUID element type
- Result arrays can be null, empty, or contain null elements where the mapped type allows them.
- Example: `WHERE id = ANY(:ids)` with `"ids" to listOf(1, 2, 3)`

**MySQL, SQLite, Oracle, MSSQL:**
- Array types are not supported
- Passing a List/Array parameter will throw `KapperUnsupportedOperationException`

See [Array Types](https://driessamyn.github.io/kapper/llms/guide/mapping.md#array-types) in the mapping guide for details and examples.

## Testing

For testing your Kapper-backed code, consider using:
- **SQLite** for in-memory or file-based tests
- **Testcontainers** for production-like integration tests

## Next Steps

- [Installation](https://driessamyn.github.io/kapper/llms/guide/installation.md) - Getting started
- [Basic Usage](https://driessamyn.github.io/kapper/llms/guide/basic-usage.md) - Your first queries
- [Performance](https://driessamyn.github.io/kapper/performance/) - Optimisation tips
