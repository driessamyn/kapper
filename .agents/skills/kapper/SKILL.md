---
name: kapper
description: Write and test Kotlin/JVM data access with Kapper, including named JDBC parameters, row mapping, transactions, and coroutine queries.
---

Use a JDBC DataSource and scope each borrowed connection with use. Write SQL in the database dialect the application runs.

## Choose an operation

Use query for multiple rows, querySingle for zero or one, execute for an affected-row count, executeAll for batches, and executeReturning for dialects supporting RETURNING. For a single-column projection use querySingleValue or queryScalar. For streaming, consume withQuerySequence inside its callback. For coroutine callers, acquire the connection inside DataSource.withConnection and collect queryAsFlow before leaving the block.

## Map values

| SQL | Kotlin target |
| --- | --- |
| VARCHAR | String or an enum constant name |
| INTEGER, BIGINT | Int, Long |
| DECIMAL | BigDecimal |
| BOOLEAN | Boolean |
| UUID | UUID |
| TIMESTAMP | LocalDateTime |
| JSON, JSONB | String |
| SQL NULL | A nullable constructor parameter |

Alias selected expressions to constructor parameter names. Use a custom mapper for derived fields, or register a read/write converter for domain types. Keep database-specific representations explicit.

## Common mistakes

1. Bind each named placeholder with a matching key, for example connection.execute("DELETE FROM users WHERE id = :id", "id" to id).
2. Keep the colon in SQL and omit it from the binding key.
3. Bind values through parameters. Choose table names and sort columns from known identifiers.
4. Expand a variable-length IN list into individually named parameters for the installed version.
5. Select exactly one column when mapping a scalar.
6. Use query when more than one matching row is valid.
7. Mark nullable database columns with nullable Kotlin types.
8. Use the connection supplied to the transaction for every statement in that transaction.
9. Let failures escape withTransaction so the transaction rolls back.
10. Consume lazy rows while their connection and cursor are open.

## Test a round trip

Add `net.samyn:kapper-test` as a `testImplementation` dependency using the same published version as
core, starting with Kapper 2.2. Import `net.samyn.kapper.test.InMemoryDatabase`. Call
`InMemoryDatabase.create(schema).use { db -> ... }` and borrow `db.dataSource.connection` in its own
`use` block. Write a row and read it through the application's mapper. SQLite retains the data until
the keeper and every borrowed connection close. Use the application's database for driver-specific types.
