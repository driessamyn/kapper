# Kapper: Technical Review and Modernisation Plan

**Date:** 28 July 2026
**Repository:** `driessamyn/kapper` (`main`, latest commit `c77a3c0`)
**Published version reviewed:** `net.samyn:kapper:2.0.0` (Maven Central, 27 March 2026)
**Scope:** full review of `core` and `coroutines`, build and publishing configuration, docs site, and positioning for AI-assisted development.

---

## How to use this document

Every finding is a numbered task with a stable ID, a priority, an effort estimate, the files involved, and acceptance criteria. Tasks are grouped into workstreams. The suggested sequencing is in [Section 12](#12-suggested-sequencing).

**Priority**

- **P0** correctness bug or blocker; a user will hit this and conclude the library is broken
- **P1** significant gap or material improvement
- **P2** worthwhile, not urgent

**Effort**

- **S** under a day
- **M** a few days
- **L** a week or more

**Confidence** is stated per task. Findings marked *verified* were confirmed by execution or by inspecting published artefacts. Findings marked *from code reading* are inferred from the source and should be confirmed with a failing test before work starts.

---

## 1. Verdict

Kapper's core architectural bet is the right one, and it has become *more* right since the project stalled. Models are far better at SQL than at any query DSL, because SQL has decades of training data behind it and Exposed's DSL has a handful of years. `connection.query<User>("SELECT ...", "id" to x)` is close to the most guessable data-access shape available on the JVM. That is a real advantage and it is currently unclaimed.

Three things stand between the library and that advantage:

1. **The query parser rejects or silently corrupts legitimate SQL.** Time literals, email addresses, Postgres parameter casts and SQL comments all fail. These are exactly the constructs a model emits on its first attempt, and the failure looks like Kapper's fault.
2. **The type system has holes that stop ordinary code working**, most notably no enum support, no extensible converter registry, and asymmetric numeric coercion.
3. **Nothing about the project is present in the retrieval path** that agents actually use. No `AGENTS.md`, no `llms.txt`, not indexed in Context7, no published skill, no MCP server.

There is also a cluster of real performance waste in the hot path, two resource-management bugs in the coroutines module, and some packaging and documentation inaccuracies that undermine a careful evaluator's first impression.

---

## 2. Workstream summary

| ID | Workstream | Tasks | Highest priority |
|---|---|---|---|
| PARSE | Query template parsing | 3 | P0 |
| TYPE | Type conversion and mapping | 7 | P0 |
| DIAG | Diagnostics and error messages | 4 | P0 |
| API | Public API gaps | 10 | P1 |
| PERF | Hot-path performance | 7 | P1 |
| CORO | Coroutines module | 4 | P0 |
| AGENT | Agent-facing surface | 7 | P1 |
| PKG | Packaging and API hygiene | 6 | P1 |
| DOCS | Documentation accuracy | 4 | P1 |
| STRAT | Strategic (compile-time mappers) | 3 | P1 |

---

## 3. PARSE: query template parsing

`internal/Query.kt::parseQuery` is a single-pass character scanner with no awareness of string literals, comments or quoted identifiers. `QueryParserTest.kt` explicitly asserts that `'`, `:` and `]` throw, so the current behaviour is a deliberate design choice that has been locked in by tests rather than an oversight. It needs revisiting.

### PARSE-1: Rewrite the template tokeniser to be literal-aware and comment-aware

- **Priority:** P0 | **Effort:** M | **Confidence:** verified (parser ported to a scratch script and exercised against the corpus in [Appendix A](#appendix-a-parser-failure-corpus))
- **Files:** `core/src/main/kotlin/net/samyn/kapper/internal/Query.kt`, `core/src/test/kotlin/net/samyn/kapper/internal/QueryParserTest.kt`

**Problem.** The following all fail today:

| Input | Behaviour |
|---|---|
| `WHERE ts > '2024-01-01 12:30:00'` | throws `KapperParseException` |
| `WHERE email = 'a@b.com'` | throws `KapperParseException` |
| `WHERE d = :date::date` | throws `KapperParseException` |
| `SELECT arr[1:2] FROM t` | throws `KapperParseException` |
| `-- filter by :id` in a comment | **silently** becomes a `?` placeholder and shifts parameter indexes |
| `data->'x' ? :key` | index desync; the literal `?` is emitted but not counted |

The comment in the source says doubled colons exist "to support e.g. type casting in PostgreSQL". `id::text` does work, but `:param::jsonb` does not, because `:` is absent from `isValidTokenSeparator()`. The Postgres idiom most likely to be needed is the one that fails.

The comment case is the worst of these, because it produces wrong SQL rather than an exception.

**Fix.** Replace the scanner with a proper tokeniser that skips, verbatim and without token extraction:

- single-quoted strings, including doubled `''` escapes
- double-quoted identifiers
- backtick identifiers (MySQL)
- bracketed identifiers `[...]` (SQL Server)
- `--` to end of line, and `/* ... */` including nesting
- dollar-quoted blocks `$tag$ ... $tag$` (Postgres)

Outside those regions, treat **any** character that is not a valid token character as a token terminator rather than throwing. Reserve `KapperParseException` for genuinely malformed templates such as an unterminated string literal.

**Also decide.**

- `-` is currently a valid token character, so `:count-1` parses as a token named `count-1`. Recommend dropping `-` from the valid set and treating it as a terminator. This is a breaking change for anyone using hyphenated parameter names, so gate it behind the next major or a flag.
- Literal `?` in a template (the Postgres `jsonb` existence operator) needs either an escape (`??`) or explicit documentation that it is unsupported. Today it silently misbinds.

**Acceptance criteria.**

- Every case in [Appendix A](#appendix-a-parser-failure-corpus) either parses correctly or throws with a message that identifies the offending position.
- A parameter followed immediately by a cast (`:id::uuid`) yields one token and preserves the cast.
- A `:name` inside a string literal or comment yields no token and is passed through untouched.
- `QueryParserTest` is rewritten; the assertions that `'`, `:` and `]` throw are removed and replaced with positive cases.
- A property-based or corpus-driven test runs the tokeniser over a set of real-world SQL statements from all supported dialects.

### PARSE-2: Cache parsed templates

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (from source: `KapperImpl` default `queryFactory = { Query(it) }`, invoked per call)
- **Files:** `core/src/main/kotlin/net/samyn/kapper/internal/KapperImpl.kt`, `internal/Query.kt`

**Problem.** Every `query`, `execute`, `executeAll` and `executeReturning` call constructs a new `Query`, which re-scans the template character by character and allocates a `StringBuilder`, a map and a list per token. The same SQL string is typically executed thousands of times.

**Fix.** A bounded cache keyed on the template string. `ConcurrentHashMap` with a size cap, or Caffeine if you are willing to take the dependency (you should not be; write the cap by hand). Dapper has cached this since 2011.

**Acceptance criteria.**

- Repeated execution of the same template parses once. Assert with a counting `queryParser` test double.
- The cache is bounded and the bound is configurable; a pathological caller generating unique SQL cannot exhaust the heap.
- JMH shows a measurable improvement on the existing `KapperBenchmark` simple-query case.

### PARSE-3: Support `IN` list expansion

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (no expansion logic exists in `ArgsFun.kt` or `setParameter`)
- **Files:** `internal/Query.kt`, `internal/ArgsFun.kt`, `internal/automapper/SQLTypesConverter.kt`

**Problem.** `WHERE id IN (:ids)` does not expand a collection into multiple placeholders. Postgres and DuckDB users can work around it with `= ANY(:ids)` because array parameters are supported for those flavours. MySQL, SQLite, SQL Server and Oracle users have no option.

**Fix.** When a bound argument is a `Collection` or `Array` and the token appears in a position that requires expansion, rewrite the placeholder to `(?, ?, ?)` at bind time. This requires the parsed query to be reusable across different collection sizes, so cache the *template* and derive the final SQL per call, or key the cache on template plus argument cardinality.

**Acceptance criteria.**

- `WHERE id IN (:ids)` works on every supported flavour with a collection argument.
- An empty collection produces a predictable, documented result rather than invalid SQL.
- Documented interaction with PARSE-2 caching.

---

## 4. TYPE: type conversion and mapping

### TYPE-1: Add a user-extensible converter registry

- **Priority:** P0 | **Effort:** M | **Confidence:** verified (`AutoConverter.kt` contains the comment "we can/should extend this to allow users to register custom converters"; the `converters` map is `private val`)
- **Files:** `internal/AutoConverter.kt`, `internal/Converters.kt`, `internal/automapper/SQLTypesConverter.kt`, new public API

**Problem.** The converter table is a private map. Users cannot add a type. Every gap in [TYPE-2](#type-2-add-enum-support) through [TYPE-5](#type-5-fill-the-missing-jdk-and-kotlin-types) is currently your problem rather than something a user can solve locally.

**Fix.** A public registry, symmetrical with `MapperRegistry`, covering both directions:

```kotlin
Kapper.converters.registerRead<MyType> { rs, field -> ... }
Kapper.converters.registerWrite<MyType> { stmt, index, value, flavour -> ... }
```

Consider whether these should be instance-scoped rather than global, given the concern raised in [PKG-5](#pkg-5-rethink-the-global-mapperregistry).

**Acceptance criteria.**

- A user can register a read and write converter for an arbitrary type without touching Kapper internals.
- Registering a converter for a type Kapper already handles either overrides it or fails loudly; the choice is documented.
- Worked example in the docs for `jsonb` mapped to a serialised domain object.

### TYPE-2: Add enum support

- **Priority:** P0 | **Effort:** S | **Confidence:** from code reading (no enum handling in `AutoConverter.converters`; a `String` value against an enum target class falls through to `KapperUnsupportedOperationException`)
- **Files:** `internal/AutoConverter.kt`, `internal/automapper/KotlinDataClassMapper.kt`, `internal/automapper/RecordMapper.kt`

**Problem.** A data class with an enum property cannot be auto-mapped. This is table stakes and is probably the single most common reason a first attempt at Kapper code fails.

**Fix.** Handle `Class.isEnum` in the converter: match by name, case-insensitively, with an option for ordinal mapping. Handle the write direction too (bind as the enum name by default).

**Acceptance criteria.**

- A data class with an enum property maps from a `VARCHAR` column.
- An unmatched enum value produces a `KapperMappingException` naming the column, the value received, and the valid constants.
- Round-trip test: write an enum parameter, read it back.

### TYPE-3: Fix asymmetric numeric coercion

- **Priority:** P0 | **Effort:** S | **Confidence:** from code reading; **write the failing tests first**
- **Files:** `internal/Converters.kt`

**Problem.** Tracing an `INTEGER` column into a Kotlin `Long` property: `SQLTypesConverter` returns a boxed `Integer` via `getNullableInt`; `KotlinDataClassMapper` sees the type mismatch and calls `autoConverter.convert`; `convertLong` has branches for `java.lang.Long`, `Float` and `BigDecimal` but **not** `Integer`, so it throws. The same applies to a `REAL`/`FLOAT` column into a `Double` property, and to `SMALLINT` into `Long`. Meanwhile `Int` from `BIGINT` works, and `Long` from `DECIMAL` works.

A related smell suggests these paths were written case by case: `convertFloat` has both an `is java.lang.Float` and an `is Float` branch, and `convertDouble` has the equivalent duplication. In Kotlin these are the same check, so the second is unreachable.

**Fix.** Replace the per-type `when` chains with a single table-driven coercion over `Number`, with explicit range checks on narrowing and a documented overflow policy. Remove the duplicate branches.

**Acceptance criteria.**

- A parameterised test covers the full matrix of source JDBC type against target Kotlin/Java numeric type, including `Byte`, `Short`, `Int`, `Long`, `Float`, `Double`, `BigDecimal` and `BigInteger`.
- Narrowing that would lose information throws `KapperParseException` with the value and both types in the message.
- No unreachable branches remain.

### TYPE-4: Handle `JDBCType.OTHER` types via the registry

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from source: the `else` branch of `sqlTypesConverter` handles only `uuid`, `binary_float` and `binary_double` by name, then throws)
- **Files:** `internal/automapper/SQLTypesConverter.kt`

**Problem.** Any column the driver reports as `OTHER` throws unless its type name is one of three special cases. That covers `jsonb`, `json`, Postgres enum types, `interval`, `inet`, `hstore`, `ltree`, `citext` and `vector`. Selecting a `jsonb` column blows up. pgvector in particular matters now, given how many new applications are storing embeddings.

**Fix.** Route unknown type names through the [TYPE-1](#type-1-add-a-user-extensible-converter-registry) registry, keyed on the driver-reported type name plus flavour. Ship built-in handling for `json` and `jsonb` mapped to `String` by default, and for `vector` mapped to `FloatArray` or `List<Float>`. Fall back to `getObject` with a clear diagnostic rather than an immediate throw.

**Acceptance criteria.**

- `SELECT jsonb_col` maps to a `String` property out of the box on Postgres.
- A user can register handling for `vector` without patching Kapper.
- The failure message for a genuinely unknown type names the column, the driver type name, the flavour, and how to register a converter.

### TYPE-5: Fill the missing JDK and Kotlin types

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from the `converters` map contents)
- **Files:** `internal/Converters.kt`, `internal/AutoConverter.kt`

Missing today: `OffsetDateTime`, `ZonedDateTime`, `OffsetTime`, `BigInteger`, `Duration`, `Period`, `Year`, `YearMonth`, `kotlin.time.Instant`, kotlinx-datetime types, Kotlin value classes (`@JvmInline`), and `java.util.Optional<T>` for Java consumers.

**Note.** There is an unmerged `kotlin-uuid-support` branch on the remote; fold it into this task.

**Acceptance criteria.** Each type has a read test, a write test, and a docs table entry. kotlinx-datetime support goes in a separate optional module so `core` does not gain the dependency.

### TYPE-6: Add scalar and single-column mapping

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (`AutoMapperFactory.createAutoMapper` accepts only `isData` and `isRecord`, and throws otherwise)
- **Files:** `internal/automapper/AutoMapperFactory.kt`, new public API

**Problem.** `connection.query<Int>("SELECT count(*) FROM t")` fails. Counting rows is the most common query in any codebase, and there is no way to do it without declaring a wrapper data class or writing a custom mapper.

**Fix.** When the target type is a supported scalar (primitives and their boxes, `String`, `UUID`, `BigDecimal`, temporals, enums, `ByteArray`), map from the single column of the result set. Add a `querySingleValue` or `queryScalar` convenience function so intent is explicit, and fail clearly if the result set has more than one column.

**Acceptance criteria.**

- `query<Int>`, `querySingle<Long>`, `querySingle<String>` and `querySingle<UUID>` all work.
- A multi-column result set with a scalar target throws with a message naming the columns returned.

### TYPE-7: Add `Map<String, Any?>` row mapping

- **Priority:** P1 | **Effort:** S | **Confidence:** verified
- **Files:** `internal/automapper/AutoMapperFactory.kt`

The equivalent of Dapper's `dynamic`. Useful for ad hoc queries, for exploratory work, and specifically for agent-driven queries where no class exists yet. `query<Map<String, Any?>>("SELECT ...")` should return one map per row keyed on column label.

---

## 5. DIAG: diagnostics and error messages

This workstream has the highest return per line of code in the whole review. When generated code fails, the exception message is the entire feedback loop, for an agent and for a human at 11pm. It also costs almost nothing, because most of the required information is already computed and then discarded.

### DIAG-1: Make mapping failures self-describing

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `Kapper.kt`, `internal/automapper/KotlinDataClassMapper.kt`, `internal/automapper/RecordMapper.kt`

**Problem.** `Kapper.query` currently does:

```kotlin
catch (e: Exception) {
    logger.error("Error creating instance of $clazz", e)
    throw KapperMappingException("Error creating mapper for $clazz", e)
}
```

The reader learns nothing actionable. `KotlinDataClassMapper` already computes a `missing` list and then discards the rest of the context.

**Fix.** Target this shape:

```
KapperMappingException: cannot map row to com.example.User
  columns returned: id (uuid), full_name (varchar), created (timestamptz)
  constructor expects: id: UUID, name: String, createdAt: Instant
  unmatched constructor parameters: name, createdAt
  unmatched columns: full_name, created
  hint: alias the columns (SELECT full_name AS name), or register a custom mapper
```

**Acceptance criteria.**

- Every `KapperMappingException` names the target class, the columns actually returned with their JDBC types, the constructor parameters expected, and the specific mismatch.
- Where there is an obvious remedy, the message states it.
- Tests assert on message content, not just exception type.

### DIAG-2: Make conversion failures self-describing

- **Priority:** P0 | **Effort:** S | **Confidence:** verified
- **Files:** `internal/AutoConverter.kt`, `internal/Converters.kt`

Current messages are of the form `Cannot auto-convert from class java.lang.Integer to long`, with no indication of which column caused it. Add the column label, the column index, the driver type name, the flavour, and a pointer to converter registration.

### DIAG-3: Make parse failures point at the character

- **Priority:** P1 | **Effort:** S | **Confidence:** verified
- **Files:** `internal/Query.kt`

`KapperParseException("'$c' is not a valid character part of the template token.")` gives no position. Include the template with a caret under the offending index.

### DIAG-4: Add a strict mode

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (no such checks exist)
- **Files:** `internal/ArgsFun.kt`, `internal/automapper/*`, new configuration surface

**Problem.** Several classes of mistake pass silently:

- an argument supplied that matches no token (currently throws, which is correct)
- a token in the template with no supplied argument (currently the parameter is simply never bound, and the driver's error is downstream and cryptic)
- a column in the result set that matches no constructor parameter (silently ignored)
- an optional constructor parameter with no matching column (silently defaulted)

Silent partial mapping is the failure mode that survives code review and reaches production.

**Fix.** A strict mode, off by default or on by default in a test configuration, that fails loudly on all of the above. Position it explicitly as the mode you run in CI and when an agent is writing the code.

**Acceptance criteria.**

- Strict mode fails on unbound tokens, unmatched columns, and silently defaulted parameters.
- The default mode's behaviour is unchanged, so this is not a breaking change.
- Documented as the recommended setting for tests.

---

## 6. API: public API gaps

### API-1: Make `withTransaction` return a value

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (`TransactionFun.kt`: `block: Connection.() -> Unit`)
- **Files:** `TransactionFun.kt`

**Problem.** Both `Connection.withTransaction` and `DataSource.withTransaction` return `Unit`, so you cannot get a value out of a transaction. This is the kind of thing that forces users into a `var` outside the block, and it is a strong smell to anyone evaluating the library.

**Fix.** Make both generic in `T`. Also unify the receiver style: the `Connection` variant uses `Connection.() -> Unit` and the `DataSource` variant uses `(Connection) -> Unit`.

### API-2: Add isolation level, read-only, and savepoint support

- **Priority:** P1 | **Effort:** M | **Confidence:** verified
- **Files:** `TransactionFun.kt`

No isolation level parameter, no read-only flag, no savepoint API.

### API-3: Handle nested `withTransaction`

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (from source: no in-transaction check)
- **Files:** `TransactionFun.kt`

**Problem.** A nested `withTransaction` will commit the outer transaction when the inner block completes. This is a silent data-integrity trap, not just an ergonomic wart.

**Fix.** Detect that a transaction is already in progress and either create a savepoint and release it on success, or fail fast with a clear message. Pick one, document it, and test it.

**Acceptance criteria.** A nested block that throws does not leave the outer transaction partially committed.

### API-4: Add a suspending transaction API

- **Priority:** P0 | **Effort:** M | **Confidence:** verified (the `coroutines` module contains only `withConnection` and `queryAsFlow`)
- **Files:** `coroutines/src/main/kotlin/net/samyn/kapper/coroutines/`

**Problem.** Coroutine users have no transaction support at all. `withTransaction` is a non-suspending extension on `Connection`, so it cannot host suspending work. This is the most glaring hole in the coroutines module.

**Fix.** `suspend fun <T> DataSource.withTransaction(context: CoroutineContext = Dispatchers.IO, block: suspend (Connection) -> T): T`, with the connection acquired inside the dispatcher (see [CORO-2](#coro-2-acquire-the-connection-inside-withcontext)). Consider a `CoroutineContext` element carrying the active connection so nested calls join the enclosing transaction, and document the thread-confinement rules explicitly.

### API-5: Add multi-mapping for joins

- **Priority:** P1 | **Effort:** L | **Confidence:** verified (no such API exists)
- **Files:** new

For a library whose pitch is "Dapper for Kotlin", the absence of a `splitOn` equivalent is the most conspicuous gap. There is no way to map a joined result set into a parent object with children without writing the mapper by hand.

Design sketch: `query<Order, Customer, OrderWithCustomer>(sql, splitOn = "id") { order, customer -> ... }`, plus a grouping helper for the one-to-many case.

### API-6: Add multiple result set support

- **Priority:** P2 | **Effort:** M | **Confidence:** verified
- **Files:** new

Dapper's `QueryMultiple`. Lower priority than API-5 but the same family.

### API-7: Add a generated keys API

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (`executeReturning` requires a `RETURNING` clause)
- **Files:** `Kapper.kt`, `internal/KapperImpl.kt`, `KapperKotlinExecuteReturningFun.kt`

`executeReturning` depends on `RETURNING`, which MySQL and older SQL Server do not support. Add a `Statement.RETURN_GENERATED_KEYS` path so insert-and-get-id works everywhere.

### API-8: Add streaming query support in core

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (`KapperImpl.query` uses `buildList`)
- **Files:** `internal/KapperImpl.kt`, new public API

`query` always materialises a `List`. Non-coroutine users have no way to stream a large result set. Add a `Sequence`-based variant with explicit resource management, following the same fetch-size and statement-cancellation pattern as `queryAsFlow`.

### API-9: Short-circuit `querySingle`

- **Priority:** P2 | **Effort:** S | **Confidence:** verified (`KapperImpl.querySingle` calls `query` then checks `results.size > 1`)
- **Files:** `internal/KapperImpl.kt`

`querySingle` materialises the entire result set before deciding it has too many rows. Stop at two. While there, consider adding `queryFirst` for the Dapper `First` versus `Single` distinction.

### API-10: Add a `Row` abstraction for custom mappers

- **Priority:** P1 | **Effort:** M | **Confidence:** verified
- **Files:** new, plus all `mapper` overloads

**Problem.** The custom mapper signature is `(ResultSet, Map<String, Field>) -> T`. It is unusual, hard to remember, and a model will get it wrong. It also leaks `Field` into every user-facing signature.

**Fix.** A thin `Row` wrapper: `row.string("name")`, `row.int("age")`, `row.uuidOrNull("id")`, `row["id"]`. Keep the existing signature underneath for compatibility and performance-critical paths, and make `Row` the documented default.

---

## 7. PERF: hot-path performance

All of these are measurable with the existing JMH harness in `benchmark/`. Do not take the improvements on faith; the point of having the harness is to record before and after.

### PERF-1: Cache parsed templates

See [PARSE-2](#parse-2-cache-parsed-templates). Listed here too because it is as much a performance fix as a correctness one.

### PERF-2: Resolve `DbFlavour` once

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `internal/DbFlavourFunc.kt`, `internal/KapperImpl.kt`, `internal/QueryExecution.kt`

**Problem.** `getDbFlavour()` is called **twice per query**: once inside `executeQuery` for parameter binding, once for `extractFields`. Each call reads `connection.metaData.databaseProductName` and runs a chain of case-insensitive `contains` checks. Cheap on most drivers, not free on all, and entirely pointless.

**Fix.** Resolve once per call and thread it through, and cache the mapping. Caching per `Connection` instance is unsafe with pooling and proxy wrappers; cache on the driver class or the product name string instead.

**Acceptance criteria.** One metadata read per query at most, asserted with a mock connection that counts `getMetaData` calls.

### PERF-3: Eliminate per-row column-name normalisation

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from source)
- **Files:** `internal/automapper/KotlinDataClassMapper.kt`, `internal/automapper/RecordMapper.kt`, `internal/automapper/FieldsConverter.kt`

**Problem.** For **every row**:

1. `FieldsConverter.convert` builds a `List<ColumnValue>`, allocating a `ColumnValue` per column.
2. `createInstance` calls `columns.associateBy { it.name.normalisedColumnName() }`, allocating a fresh `HashMap` and recomputing `lowercase().replace("_", "").replace("-", "")`, which is three string allocations per column.
3. An `args` map keyed on `KParameter` is built and populated.

So for a ten-column, ten-thousand-row result set you are doing several hundred thousand avoidable string allocations.

**Fix.** Compute the binding from column index to constructor parameter position **once per result-set shape**, cache it on the mapper keyed on the column-label list, then per row fill a positional array directly from the `ResultSet`. `ColumnValue` and the intermediate list disappear entirely.

**Acceptance criteria.** Normalisation happens once per result set, not once per row per column. Verify with an allocation profiler or a counting test double, and record the JMH delta.

### PERF-4: Replace `callBy` with a positional invoker

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from source)
- **Files:** `internal/automapper/KotlinDataClassMapper.kt`

`reflectionData.constructor.callBy(args)` is the slow path in kotlin-reflect, because it has to reconcile optional parameters. Once PERF-3 gives you a positional binding, use `call(*args)` where no optional parameters are involved, or build a `MethodHandle` or `LambdaMetafactory` invoker once per class. Keep `callBy` only for the case where optional parameters are genuinely being defaulted.

### PERF-5: Hoist reflection out of `RecordMapper`'s row loop

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `internal/automapper/RecordMapper.kt`

**Problem.** `createInstance` calls `clazz.getDeclaredConstructor(*recordComponents.map { it.type }.toTypedArray())` on **every row**, rebuilding the parameter type array each time. This is closer to a bug than an optimisation.

**Fix.** Resolve the canonical constructor in `init`, call `setAccessible` once, and cache. Consider a `MethodHandle`. Note also that unlike `KotlinDataClassMapper`, `RecordMapper` has no static reflection cache; that is mostly masked by `MapperRegistry` caching mapper instances, but it is inconsistent.

### PERF-6: Replace the `JDBCType` linear scan

- **Priority:** P2 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `internal/Metadata.kt`

`Int.jdbcType()` does `JDBCType.entries.firstOrNull { it.vendorTypeNumber == this }` per column per query. Replace with a static `Map<Int, JDBCType>` built once.

### PERF-7: Chunk `executeAll` batches

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `internal/KapperImpl.kt`, `KapperKotlinBatchExecuteFun.kt`

**Problem.** `executeAll` accumulates one cleanup lambda per object into a `mutableListOf`, with no chunking and no flush, and only invokes them after `executeBatch()`. Memory grows linearly with the batch, and any driver-side array resources are held for the whole batch. A million-row batch will not end well.

**Fix.** Add an optional `batchSize` parameter that calls `executeBatch()` and runs cleanups periodically, accumulating the returned counts. Also expose `executeLargeBatch` for row counts beyond `Int.MAX_VALUE`.

**Acceptance criteria.** A large batch completes with bounded memory. The returned counts across chunks are correctly concatenated, and the semantics of a partial failure mid-batch are documented.

---

## 8. CORO: coroutines module

Two real bugs here, both of which defeat the purpose of the module.

### CORO-1: Make `queryAsFlow` cold

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `coroutines/src/main/kotlin/net/samyn/kapper/coroutines/KapperKotlinFlowQueryFun.kt`

**Problem.** `queryAsFlow` executes the query **eagerly**, outside the `flow { }` builder:

```kotlin
this.executeQuery(Query(sql), args.toMap(), fetchSize).let { rs ->
    return queryFlow(rs, mapper, sql, this.getDbFlavour())
}
```

`extractFields` is also called eagerly inside `queryFlow`. Three consequences:

1. The flow is not cold, contrary to every expectation a Kotlin developer brings to a `Flow`.
2. The blocking JDBC call runs on the caller's thread, not the collector's dispatcher.
3. **If the flow is never collected, the `ResultSet` and `Statement` leak**, because `rs.close()` only runs in the builder's `finally`.

**Fix.** Move execution inside the `flow { }` builder, use `.use { }` for the result set, and keep the existing statement-cancellation behaviour.

**Acceptance criteria.** A test that creates a flow and never collects it leaves no open statement or result set. A test that cancels mid-collection closes both.

### CORO-2: Acquire the connection inside `withContext`

- **Priority:** P0 | **Effort:** S | **Confidence:** verified (from source)
- **Files:** `coroutines/src/main/kotlin/net/samyn/kapper/coroutines/DatasourceWithConnection.kt`

**Problem.**

```kotlin
this.connection.use { connection ->
    return withContext(context) { block(connection) }
}
```

`getConnection()` blocks, potentially for the full pool timeout, and `close()` blocks too. Both happen on the calling thread, which could be `Dispatchers.Default` or a Netty event loop. The one thing this function exists to do is the one thing it does not do.

**Fix.**

```kotlin
withContext(context) { this@withConnection.connection.use { block(it) } }
```

**Acceptance criteria.** A test asserting that connection acquisition happens on the specified dispatcher. Document that the connection must not escape the block.

### CORO-3: Add `flowOn` and document threading

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (no `flowOn` anywhere in the module)
- **Files:** `KapperKotlinFlowQueryFun.kt`, `docs/guide/coroutines.md`

There is no `flowOn(Dispatchers.IO)` in the module at all, so blocking JDBC work runs wherever the collector happens to be. Add it, make the dispatcher configurable, and document the thread-confinement rules for JDBC connections explicitly. A connection is not safe to use from multiple threads, and the current API does nothing to prevent it.

### CORO-4: Add suspending `execute` and `querySingle`

- **Priority:** P1 | **Effort:** S | **Confidence:** verified
- **Files:** `coroutines/src/main/kotlin/`

Only `queryAsFlow` and `withConnection` exist. Writes and single-row reads have no suspending form, so users have to wrap them by hand.

---

## 9. AGENT: agent-facing surface

Nothing in this section changes the library's behaviour. It changes whether an agent reaches for Kapper at all, which is the actual question being asked.

### AGENT-1: Add `AGENTS.md` at the repository root

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (no such file exists)
- **Files:** `AGENTS.md`

The convention is now stewarded by the Agentic AI Foundation under the Linux Foundation, is read natively by 30 or more tools including Claude Code, Copilot, Cursor, Codex, Gemini CLI, Windsurf, Devin and Aider, and is present in more than 60,000 repositories as of mid-2026.

One caveat worth respecting: research has found that LLM-generated `AGENTS.md` files *reduced* task success in five of eight tested settings, because models produce generic advice the agent already knows. Write it by hand. Include only project-specific facts an agent could not infer: the Gradle commands, the `integrationTest` source set and its Testcontainers requirement, the ktlint-on-compile behaviour, the Kover 90 per cent gate, the conventional-commit release pattern, and the fact that `net.samyn.kapper.internal` is not a stable API. One real command is worth three paragraphs of description.

Note this file is for contributors working **on** Kapper, which is a different audience from AGENT-2 and AGENT-4.

### AGENT-2: Publish `llms.txt` and `llms-full.txt`

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (both return 404 on the live site today)
- **Files:** `docs/`, `docs/.vitepress/config.ts`, `.github/workflows/docs.yml`

Mintlify reports that nearly half of documentation-site traffic now comes from AI agents rather than human browsers. Your docs are VitePress and already markdown, so generating both files is a small build task.

- `llms.txt`: the index. One H1, a blockquote summary, then sections of annotated links.
- `llms-full.txt`: the complete API surface plus one worked example per feature, sized to drop into a context window whole. This is the file that matters most.
- Also emit a `.md` variant of every page, which is the Stripe pattern and now widely expected.

**Acceptance criteria.** Both files served from the GitHub Pages site, regenerated on every docs build, and validated against the llmstxt.org layout.

### AGENT-3: Submit the project to Context7

- **Priority:** P1 | **Effort:** S | **Confidence:** verified (searching Context7 for "kapper" returns SQLAlchemy, Dapper and EF Core; Exposed is indexed and verified with a trust score of 10)
- **Files:** none, external submission

This is a form submission and it puts Kapper into the tool path of every agent that reaches for Context7 when a user says "use Kapper". Depends on AGENT-2 being in place first, since the quality of the index depends on the quality of the markdown.

### AGENT-4: Publish a distributable skill

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (no such artefact exists)
- **Files:** new repository or subdirectory

A `SKILL.md` covering the API surface, the parameter-binding rules, the supported type table, the transaction patterns, and the ten most common mistakes. Distributed as a Claude Code plugin or marketplace entry. This is the artefact that turns "the model has never heard of this library" into "the model gets it right first time", and it is the direct counterpart to AGENT-1: that file is for agents working on Kapper, this one is for agents working *with* it.

### AGENT-5: Build a schema-aware MCP server

- **Priority:** P1 | **Effort:** L | **Confidence:** verified that none exists; the competitive claim is my impression and I have not surveyed exhaustively
- **Files:** new module

Docs-over-MCP is table stakes now and adds little. The differentiated version points at a JDBC URL and exposes tools to:

- introspect the schema (tables, columns, types, keys, indexes)
- generate a Kotlin data class or Java record matching a given query
- validate that a SQL template's named parameters match a supplied argument set, using the real tokeniser
- `EXPLAIN` a query against the live database

That closes the loop. An agent can verify its own database code before running it, which is the single biggest weakness in AI-assisted data-access work today. This is the most defensible thing on the list and the clearest fit with the argument you have been making publicly about validation and judgement being the scarce resource.

### AGENT-6: Add a canonical snippets page

- **Priority:** P1 | **Effort:** S | **Confidence:** verified
- **Files:** `docs/`

One blessed way to do each of the twenty most common tasks. Models pattern-match hard on examples, so as far as they are concerned the examples *are* the API. Cover: select many, select one, select scalar, insert, insert and return id, update, delete, batch insert, transaction with a return value, join, streaming, custom mapper, enum property, nullable column, `IN` list, `jsonb`, coroutines, and testing.

### AGENT-7: Ship a `kapper-test` module

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (no such module in `settings.gradle.kts`)
- **Files:** new module

**Problem.** An agent writing Kapper code today cannot verify its own work. The integration test path needs Docker and Testcontainers, which agents generally cannot run.

**Fix.** An in-memory harness: apply DDL from a string or file, get a `DataSource` backed by SQLite or DuckDB, run assertions. Fast enough to run on every edit. This turns Kapper from a library an agent writes blind into one where the loop closes in seconds, and it benefits human users identically.

---

## 10. PKG: packaging and API hygiene

### PKG-1: Fix the "Zero Dependencies" claim

- **Priority:** P1 | **Effort:** S | **Confidence:** verified against the published POM
- **Files:** `README.md`, `docs/index.md`

`README.md` line 54 claims "zero external dependencies" and `docs/index.md` has a "Zero Dependencies" feature card. The published `kapper-2.0.0.pom` declares:

```
org.jetbrains.kotlin:kotlin-stdlib   compile
org.jetbrains.kotlin:kotlin-reflect  runtime
org.slf4j:slf4j-api                  runtime
```

kotlin-reflect is not a small dependency. Either restate the claim honestly ("two small runtime dependencies, no framework"), or make it true via [STRAT-1](#strat-1-ksp-generated-mappers). Leaving a checkable claim that is false is the worst of the three options.

### PKG-2: Fix the duplicated POM metadata

- **Priority:** P2 | **Effort:** S | **Confidence:** verified against the published POM
- **Files:** `buildSrc/src/main/kotlin/kapper.library-publish.gradle.kts`

The published POM repeats the licence block three times and the developer block three times. Almost certainly the `publishing { }` publication and the `deployer { }` `projectInfo` block overlapping. Cosmetic, but it is one of the first things a careful evaluator sees.

### PKG-3: Add `Automatic-Module-Name`

- **Priority:** P2 | **Effort:** S | **Confidence:** verified (the published jar manifest contains only `Implementation-Title` and `Implementation-Version`)
- **Files:** `buildSrc/src/main/kotlin/kapper.library-conventions.gradle.kts`

JPMS consumers currently get a module name derived from the filename. Add `Automatic-Module-Name: net.samyn.kapper` and the equivalent for the coroutines module.

### PKG-4: Add GraalVM reachability metadata

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (no `META-INF/native-image/**` in the published jar)
- **Files:** `core/src/main/resources/META-INF/native-image/net.samyn/kapper/`

The automapper is reflection-based, so native image, Spring Native and Quarkus users will hit runtime failures. Ship `reflect-config.json` as a stopgap. The real fix is [STRAT-1](#strat-1-ksp-generated-mappers), which removes the reflection entirely.

### PKG-5: Rethink the global `MapperRegistry`

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from source)
- **Files:** `MapperRegistry.kt`, `Kapper.kt`

**Problem.** `Kapper.mapperRegistry` is a static mutable singleton on the companion object. `register` throws if a mapper already exists for the class, there is no unregister, and `Kapper.createInstance()` implies per-instance state while the registry is shared. Consequences:

- two libraries in the same JVM registering a mapper for the same class collide irrecoverably
- tests become order-dependent, and there is no way to reset between them
- the design is internally incoherent about whether Kapper is a singleton or not

**Fix.** Scope the registry to the `Kapper` instance, keep a default global instance for convenience, add `unregister` and `clear`, and decide explicitly what `createInstance()` means.

### PKG-6: Lock down the public API surface

- **Priority:** P1 | **Effort:** M | **Confidence:** verified (from source)
- **Files:** `buildSrc/src/main/kotlin/kapper.library-conventions.gradle.kts`, `internal/**`

**Problem.** `net.samyn.kapper.internal` is public API in practice. The coroutines module imports `Query`, `executeQuery`, `extractFields`, `getDbFlavour` and `logger` from it, and `SQLTypesConverter.kt` declares public `ResultSet.getNullableX` extensions. There is no `explicitApi()` and no binary compatibility checking. You went to 2.0.0 without either.

**Fix.**

- enable `explicitApi()` in the Kotlin configuration
- add `binary-compatibility-validator` with a checked-in `.api` dump, and gate CI on it
- promote what is genuinely needed cross-module into a supported package, and gate the rest behind an opt-in annotation (`@KapperInternalApi` with `@RequiresOptIn`)

**Acceptance criteria.** CI fails on an unintended public API change. The `internal` package is either genuinely internal or explicitly marked as unstable.

---

## 11. DOCS: documentation accuracy

### DOCS-1: Replace "probably many others" with a support matrix

- **Priority:** P1 | **Effort:** M | **Confidence:** verified
- **Files:** `docs/index.md`, `docs/guide/database-support.md`, `README.md`

`docs/index.md` currently says support for "PostgreSQL, MySQL, SQLite, Oracle, MS SQL Server and probably many others". "Probably" does not survive an evaluation. Replace the badge wall with a tiered matrix: which flavours are integration-tested in CI, which are community-reported, and which features (arrays, `RETURNING`, generated keys, `IN` expansion) work on each.

There are unmerged compat branches on the remote for ClickHouse, TiDB, YugabyteDB, StarRocks and Firebird. Merging those with matrix entries is worth more than adding another logo.

### DOCS-2: Fix the docs link inconsistency

- **Priority:** P2 | **Effort:** S | **Confidence:** verified
- **Files:** `README.md`

The README uses `kapper.samyn.net` as link text while the URL points at `driessamyn.github.io/kapper`. Pick one and consider whether a custom domain is worth it now.

### DOCS-3: Document the type support matrix

- **Priority:** P1 | **Effort:** M | **Confidence:** verified
- **Files:** `docs/guide/mapping.md`

A table of source JDBC type against supported target type, per flavour, generated from the tests so it cannot drift. This is the single most useful page for both humans and agents, and it currently does not exist in that form.

### DOCS-4: Document the threading and resource-ownership contract

- **Priority:** P1 | **Effort:** S | **Confidence:** verified
- **Files:** `docs/guide/coroutines.md`, `docs/guide/basic-usage.md`

Who closes the connection, who closes the result set, what is safe to share across threads, what happens on cancellation. Currently implicit, and the coroutines bugs in [Section 8](#8-coro-coroutines-module) exist partly because it was never written down.

---

## 12. STRAT: compile-time mappers

### STRAT-1: KSP-generated mappers

- **Priority:** P1 | **Effort:** L | **Confidence:** verified that no such module exists
- **Files:** new module

This is the strategic bet, and it collapses four separate problems into one piece of work:

1. removes the `kotlin-reflect` dependency, making [PKG-1](#pkg-1-fix-the-zero-dependencies-claim) true rather than merely restated
2. removes all per-row reflection cost, superseding [PERF-3](#perf-3-eliminate-per-row-column-name-normalisation) and [PERF-4](#perf-4-replace-callby-with-a-positional-invoker)
3. makes the library GraalVM native-image safe by construction, superseding [PKG-4](#pkg-4-add-graalvm-reachability-metadata)
4. opens the door to compile-time verification that a data class matches a query

It is also the most defensible thing you could build in this space, and it is the version of the project that best matches the argument you have been making publicly: move validation left so that a mistake surfaces at compile time rather than in production. That is precisely the value proposition for AI-generated code.

### STRAT-2: Compile-time SQL validation

- **Priority:** P2 | **Effort:** L | **Confidence:** design proposal, unvalidated
- **Files:** new

Once STRAT-1 exists, the KSP processor can also parse the SQL string literal at compile time and check that the named parameters in the template match the arguments supplied at the call site. Fully static for literal SQL, skipped for dynamically built strings. This turns the most common category of Kapper mistake into a compile error.

Combined with [AGENT-5](#agent-5-build-a-schema-aware-mcp-server), which can check the SQL against a live schema, this is a genuinely differentiated position: the JVM data-access library where an agent's mistakes are caught before the code runs.

### STRAT-3: Positioning

- **Priority:** P1 | **Effort:** S | **Confidence:** judgement
- **Files:** `README.md`, `docs/index.md`, blog post

The current pitch is "lightweight, Dapper-inspired, fast". Fast is table stakes and lightweight is a claim that does not currently hold. The available position is stronger and unclaimed:

> The JVM data-access library designed for the era when most SQL is written by a model. SQL-first because models already know SQL. Errors that tell you how to fix them. Verification before the query runs.

Every P0 in this document supports that claim. Nothing in the current messaging does.

---

## 13. Suggested sequencing

**Milestone 1: stop the bleeding** (the library should not be the thing that breaks)

PARSE-1, PARSE-2, TYPE-2, TYPE-3, TYPE-6, DIAG-1, DIAG-2, CORO-1, CORO-2, API-1, API-3

This is the set where a user's first attempt currently fails through no fault of their own. Everything here is P0. PARSE-1 and DIAG-1 alone change the experience of the library more than anything else on the list.

**Milestone 2: make it extensible and honest**

TYPE-1, TYPE-4, TYPE-5, TYPE-7, DIAG-3, DIAG-4, API-4, API-7, API-8, API-10, PKG-1, PKG-5, PKG-6, DOCS-1, DOCS-3, DOCS-4

TYPE-1 is the keystone: once users can register their own converters, every future type gap becomes their problem rather than yours.

**Milestone 3: be present where agents look**

AGENT-1, AGENT-2, AGENT-3, AGENT-4, AGENT-6, AGENT-7, STRAT-3

Cheap, mostly documentation, and nothing else in this document matters if an agent never reaches for the library. Do not start this before Milestone 1, because driving traffic to a library that fails on a time literal is worse than not driving traffic at all.

**Milestone 4: performance and the strategic bet**

PERF-2, PERF-5, PERF-6, PERF-7, then PERF-3 and PERF-4 (or skip straight to STRAT-1), API-2, API-5, API-9, PKG-2, PKG-3, PKG-4, DOCS-2

**Milestone 5: differentiation**

STRAT-1, STRAT-2, AGENT-5, API-6

**If you only do three things:** PARSE-1, DIAG-1, and AGENT-2 plus AGENT-4. The first fixes the worst bug, the second changes every failure into a fixable one, and the third and fourth are the only reason an agent would pick Kapper in the first place.

---

## Appendix A: parser failure corpus

Verified by porting `parseQuery` to a scratch script and running it. Use these as the initial test corpus for PARSE-1.

**Currently throws `KapperParseException`:**

```sql
SELECT * FROM t WHERE ts > '2024-01-01 12:30:00'
SELECT * FROM t WHERE name = 'a:b'
SELECT * FROM t WHERE email = 'a@b.com'
SELECT arr[1:2] FROM t
SELECT * FROM t WHERE d = :date::date
```

**Currently produces wrong SQL silently:**

```sql
SELECT * FROM t -- filter by :id
 WHERE id = :id
-- the commented :id becomes a placeholder; both get index 1 and 2

SELECT * FROM t WHERE data->'x' ? :key
-- becomes: data->'x' ? ?  with :key bound at index 1, so the jsonb operator
-- is treated as a parameter position by the driver
```

**Currently works, keep as regression tests:**

```sql
SELECT * FROM t WHERE id = :id
SELECT * FROM t WHERE a = :a AND b = :b
SELECT id::text FROM t WHERE id = :id
SELECT * FROM t WHERE id IN (:ids)
UPDATE t SET x = :x WHERE id = :id RETURNING *
SELECT * FROM t WHERE json_col @> :val
SELECT CAST(:x AS int)
SELECT * FROM t WHERE a = :a	AND b=:b
SELECT * FROM t WHERE a=:a)
SELECT * FROM t WHERE id = :id OR parent_id = :id
```

**Also worth adding** (behaviour unverified, likely broken):

```sql
SELECT * FROM t WHERE x = :a+1
SELECT * FROM t WHERE x = :count-1
SELECT /* :not_a_param */ * FROM t WHERE id = :id
SELECT * FROM "weird:column" FROM t
SELECT * FROM [dbo].[Table] WHERE id = :id
CREATE FUNCTION f() RETURNS void AS $$ BEGIN ... :not_a_param ... END $$
SET @x = 1
SELECT * FROM t WHERE name = 'it''s a :test'
```

---

## Appendix B: verification method and caveats

**Verified by execution or artefact inspection:**

- Parser behaviour, by porting `parseQuery` to a scratch script and running the corpus in Appendix A. The port was made from the source line by line, but it is a port, so confirm each case with a Kotlin test before treating it as settled.
- Published dependencies, POM metadata duplication, jar manifest contents and the absence of native-image metadata, by downloading `kapper-2.0.0.pom` and `kapper-2.0.0.jar` from Maven Central.
- Absence of `llms.txt`, `llms-full.txt` and `AGENTS.md`, by HTTP request against the live docs site and by listing the repository root.
- Absence from the Context7 index, and Exposed's presence in it, by querying the Context7 search API.
- All statements about what code does or does not exist, by reading the source.

**From code reading, not executed:**

- The numeric coercion failures in TYPE-3. The trace is: `SQLTypesConverter` returns a boxed `Integer` for `JDBCType.INTEGER`; `KotlinDataClassMapper` compares against `javaObjectType` and finds a mismatch; it calls `autoConverter.convert(value, prop.type.java)` where `prop.type.java` for a Kotlin `Long` is the primitive `long.class`, which is the key present in the `converters` map; `convertLong` has no `Integer` branch and throws. I am reasonably confident but this depends on a subtlety of Kotlin's `KClass.java` versus `javaObjectType`, so write the failing test first.
- The absence of enum support in TYPE-2, by the same reasoning path.
- The `is java.lang.Float` versus `is Float` duplication being the same check. This is standard Kotlin semantics but worth confirming with a compiler warning check.

**Judgement, not fact:**

- That no equivalent schema-aware MCP server exists for JVM data access (AGENT-5). This is my impression, not the result of an exhaustive survey.
- All positioning and prioritisation recommendations, including the sequencing in Section 12.

**External claims, sourced:**

- AGENTS.md adoption figures, tool support, Linux Foundation stewardship, and the research finding that LLM-generated AGENTS.md files reduce task success, from published 2026 write-ups of the convention. Worth re-checking before you cite them anywhere public.
- The Mintlify figure on agent traffic to documentation sites, reported second-hand in a 2026 survey article and attributed to Mintlify's own blog. Verify against the primary source before quoting it.
