# Comparing Database Access Libraries

A database operation needs a SQL statement, bound values and a connection. A read also needs to turn returned columns into application data. The transaction boundary determines which operations commit or roll back together. The choice of library determines which of those responsibilities stay in your code.

## Who Writes the Query?

| Library | How you express a query | How you get application objects | Where you set the transaction scope |
| --- | --- | --- | --- |
| JDBC | SQL in a `PreparedStatement` | Read a `ResultSet` and construct objects | JDBC `Connection` |
| Kapper | SQL passed to a JDBC `Connection` extension | Automatic mapping to Kotlin data classes or Java records, or a custom row mapper | JDBC `Connection` or Kapper's `withTransaction` helper |
| JetBrains Exposed | Typed Kotlin SQL DSL over table and column definitions | Map DSL rows to your own objects, or use the separate DAO API for entities | Exposed `transaction` for JDBC, with a separate R2DBC API |
| Ktorm | Typed Kotlin SQL DSL or entity sequence API | Map DSL rows or use table bindings to populate entities | Ktorm `Database.useTransaction` |
| Hibernate ORM | Entity operations, HQL, the Criteria API or native SQL | Map entities or query projections. A stateful session tracks its managed entities | Hibernate or JPA transaction API, or an application-managed transaction boundary |

[JDBC connection API](https://docs.oracle.com/en/java/javase/17/docs/api/java.sql/java/sql/Connection.html) · [Exposed APIs](https://www.jetbrains.com/help/exposed/about.html) · [Exposed transactions](https://www.jetbrains.com/help/exposed/transactions.html) · [Ktorm entity queries](https://www.ktorm.org/en/entity-finding.html) · [Ktorm transactions](https://www.ktorm.org/en/transaction-management.html) · [Hibernate ORM user guide](https://docs.hibernate.org/orm/7.0/userguide/html_single/)

## One Lookup with Kapper and Exposed

Consider reading a hero's name from an existing PostgreSQL table with a UUID primary key. Both examples return a `HeroSummary?`. A missing row produces `null`.

With Kapper, the SQL specifies the projection and filter. Kapper binds the UUID and maps the selected columns to the data class. The caller supplies the connection.

```kotlin
import net.samyn.kapper.querySingle
import java.sql.Connection
import java.util.UUID

data class HeroSummary(val id: UUID, val name: String)

fun findHero(connection: Connection, id: UUID): HeroSummary? =
    connection.querySingle<HeroSummary>(
        "SELECT id, name FROM super_heroes WHERE id = :id",
        "id" to id,
    )
```

With Exposed's JDBC DSL, Kotlin column objects specify the projection and filter. Exposed generates the SQL and binds the UUID. The caller supplies an Exposed `Database`, and the lookup maps the row within an Exposed transaction. [Exposed CRUD operations](https://www.jetbrains.com/help/exposed/dsl-crud-operations.html)

```kotlin
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.UUID

object Heroes : Table("super_heroes") {
    val id = javaUUID("id")
    val name = varchar("name", 100)
    override val primaryKey = PrimaryKey(id)
}

data class HeroSummary(val id: UUID, val name: String)

fun findHero(database: Database, id: UUID): HeroSummary? =
    transaction(database) {
        Heroes.select(Heroes.id, Heroes.name)
            .where { Heroes.id eq id }
            .singleOrNull()
            ?.let { HeroSummary(it[Heroes.id], it[Heroes.name]) }
    }
```

The Exposed expression uses typed columns, so the Kotlin compiler can check the type of the ID passed to `eq`. Both approaches depend on the deployed schema. With Kapper, the database checks SQL syntax and column names at execution, and Kapper maps the returned names and types.

## What This Means for an Application

- **JDBC** lets you choose exactly how to bind values and read rows. Kapper keeps the same connection and SQL model and handles prepared statements, parameter binding and row mapping.
- **Kapper** fits codebases that keep queries in SQL, including existing queries and database-specific features. Application code chooses when to issue writes and can return a purpose-built projection for each query.
- **Exposed and Ktorm** fit Kotlin codebases that want to build queries from typed columns. Their DSLs make it possible to compose predicates in Kotlin. Exposed also offers entity access through its JDBC DAO API and non-blocking access through its R2DBC DSL. Ktorm offers sequence-style entity queries. [Exposed modules](https://www.jetbrains.com/help/exposed/adding-dependencies.html) · [Ktorm entity queries](https://www.ktorm.org/en/entity-finding.html)
- **Hibernate ORM** fits applications that work with managed entities and relationships. In a stateful session, Hibernate can detect changes to managed objects and issue SQL at flush time. Fetch plans and session boundaries affect when related data is loaded and how many statements run. [Hibernate ORM user guide](https://docs.hibernate.org/orm/7.0/userguide/html_single/)

## What the Benchmarks Measure

The JMH suite exercises a lookup by primary key, a 100-row read, a join, a single-row insert and a single-row update on the same schema and seed data. It reuses a JDBC connection and includes result materialisation and the transaction work each strategy performs. The Exposed strategy exercises its JDBC DSL, using one transaction per operation. Hibernate exercises its stateful session. The current fixture restores auto-commit after seeding so writes through JDBC auto-commit and framework-managed transactions each include a commit.

Published charts describe their measured versions and configurations. The current suite can run Exposed alongside the other strategies on SQLite and PostgreSQL. Benchmark your own query shapes, result sizes and transaction boundaries when those differ from this workload.

## Next Steps

- [Kapper vs Hibernate](https://driessamyn.github.io/kapper/examples/comparisons/hibernate.html) and [Kapper vs Ktorm](https://driessamyn.github.io/kapper/examples/comparisons/ktorm.html) for side-by-side examples.
- [Performance comparisons](https://driessamyn.github.io/kapper/performance/comparisons.html) for published measurements and instructions to run the Exposed comparison.
- [Mapping](https://driessamyn.github.io/kapper/llms/guide/mapping.md) and [Transaction management](https://driessamyn.github.io/kapper/llms/guide/transactions.md) for Kapper's row mapping and JDBC transaction APIs.
