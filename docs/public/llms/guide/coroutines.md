# Coroutines Support

Kapper provides excellent support for Kotlin coroutines through the `kapper-coroutines` module.

## Quick Start

Add the coroutines dependency:

```kotlin
dependencies {
    implementation("net.samyn:kapper-coroutines:latest")
}
```

Use the `withConnection` extension function:

```kotlin
dataSource.withConnection { connection ->
    val heroes = connection.query<SuperHero>("SELECT * FROM super_heroes")
    // Process heroes...
}
```

## Detailed Guide

For a comprehensive guide with examples and best practices, see our detailed blog post:

**[📖 Coroutine Support in Kapper 1.1](https://driessamyn.github.io/kapper/blog/02_coroutine_support.html)**

This covers:
- Installation and setup
- Using `withConnection`
- Sequential vs concurrent execution
- Transaction handling with coroutines
- Best practices and performance considerations

## Threading and Resource Ownership

The coroutine API follows the same ownership rules as the core API, with one addition: `withConnection` manages the connection for you.

### `withConnection` owns the connection

`DataSource.withConnection { }` opens a connection, runs your block on `Dispatchers.IO` (or a context you pass), and closes the connection when the block returns — even if the block throws or is cancelled:

```kotlin
dataSource.withConnection { connection ->
    val heroes = connection.query<SuperHero>("SELECT * FROM super_heroes")
    // the connection is closed for you when this block returns
}
```

Do not let the connection escape the block. Returning it, capturing it in a longer-lived object, or launching a coroutine that outlives the block all risk using a closed connection.

### `queryAsFlow` and the result set

`Connection.queryAsFlow()` returns a `Flow` and closes the underlying result set (and statement) when the flow completes or is cancelled. It does **not** close the connection — you own that, so collect the flow while the connection is still open:

```kotlin
dataSource.withConnection { connection ->
    connection.queryAsFlow<SuperHero>("SELECT * FROM super_heroes")
        .collect { hero -> println(hero) }
}
```

### Threading

A JDBC `Connection` is not thread-safe. Do not share one connection across coroutines, and do not run concurrent queries on the same connection. `withConnection` gives each call its own connection, so the safe pattern is one connection per coroutine.

The coroutine API runs blocking JDBC work on a supplied `CoroutineContext`, defaulting to `Dispatchers.IO`. If the supplied context uses the caller's dispatcher (or is `EmptyCoroutineContext`), the work can run on the caller's thread — the default simply moves it off the caller's thread in the common case:

- `DataSource.withConnection { }` acquires and closes the connection on the given context.
- `Connection.execute(...)` and `Connection.querySingle(...)` run the blocking JDBC call inside the given context.
- `Connection.queryAsFlow(...)` applies `flowOn` with the given context, so the flow body (statement execution, result-set iteration, mapping) runs there too.

Pass a different context to pin the work to a specific dispatcher, for example a dedicated single-thread executor. Close the dispatcher when you are done with it:

```kotlin
import kotlinx.coroutines.asCoroutineDispatcher
import net.samyn.kapper.coroutines.queryAsFlow
import java.util.concurrent.Executors

Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { dispatcher ->
    connection.queryAsFlow<SuperHero>("SELECT * FROM super_heroes", context = dispatcher)
        .collect { hero -> println(hero) }
}
```

**Behaviour change**: previously `queryAsFlow` ran on the collector's thread. It now runs on `Dispatchers.IO` by default (or the supplied context). To keep the flow on the collecting coroutine's dispatcher, pass `context = EmptyCoroutineContext` — do not pass `currentCoroutineContext()`, because `flowOn` rejects a context that contains a `Job`.

**Mapper contract**: a custom mapper must return values detached from the `ResultSet`. The flow can read ahead of the collector, so row-bound resources (streams, blobs) may already be invalid by the time the collector receives the value. Copy cursor-backed values before returning them, even when the mapper wraps them in a data class or record.

### Suspending `execute` and `querySingle`

`Connection.execute(...)` and `Connection.querySingle(...)` are suspending variants of the core blocking functions. They take an optional trailing `context` parameter (default `Dispatchers.IO`) and run the blocking work inside it:

```kotlin
val rowsAffected = connection.execute(
    sql = "UPDATE users SET active = :active WHERE id = :id",
    "active" to false,
    "id" to 1
)

val user: User? = connection.querySingle(
    sql = "SELECT id, name FROM users WHERE id = :id",
    "id" to 1
)
```

`querySingle` returns `null` when the query yields no results and throws if it yields more than one, exactly like the core function.

### Cancellation

When the coroutine collecting a `queryAsFlow` flow is cancelled, Kapper closes the result set and cancels the underlying statement. `queryAsFlow` sets a fetch size (1000 rows by default) so the database driver can abandon an in-flight query rather than draining the whole result set first.

## API Reference

For complete API documentation, see:
- [**kapper-coroutines API Reference**](https://driessamyn.github.io/kapper/llms/api/kapper-coroutines.md)

## Next Steps

- See [Transactions](https://driessamyn.github.io/kapper/llms/guide/transactions.md) for coroutine transaction handling
- Explore [Performance Tuning](https://driessamyn.github.io/kapper/llms/guide/performance-tuning.md) for async operation optimisation
- Learn about [Examples](https://driessamyn.github.io/kapper/examples/) for real-world coroutine patterns
