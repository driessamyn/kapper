# net.samyn.kapper.coroutines
## Functions
### execute

```kotlin
suspend fun Connection.execute(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): Int
```

Execute a SQL statement and return the number of affected rows, on the given dispatcher.

### queryAsFlow

```kotlin
inline fun <reified T : Any> Connection.queryAsFlow(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): Flow<T>
```

Execute a SQL query and map the results to a Flow of instances of the specified class.

```kotlin
inline fun <reified T : Any> Connection.queryAsFlow(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>, fetchSize: Int = 1000, context: CoroutineContext = Dispatchers.IO): Flow<T>
```

Execute a SQL query and map the results to a Flow of instances of the specified class with a custom mapper.

### querySingle

```kotlin
inline suspend fun <reified T : Any> Connection.querySingle(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.

```kotlin
inline suspend fun <reified T : Any> Connection.querySingle(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```

Maps up to one result through [`mapper`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/query-single.html) on [`context`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/query-single.html), which defaults to Dispatchers.IO. Returns null for an empty result and throws KapperResultException if more than one row is returned.

```kotlin
suspend fun <T : Any> Connection.querySingle(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.

```kotlin
suspend fun <T : Any> Connection.querySingle(clazz: KClass<T>, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```

Maps up to one result through [`mapper`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/query-single.html) on [`context`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/query-single.html), which defaults to Dispatchers.IO. Returns null for an empty result and throws KapperResultException if more than one row is returned.

### withConnection

```kotlin
inline suspend fun <T> DataSource.withConnection(crossinline block: suspend (Connection) -> T): T
```

Acquires a JDBC connection on Dispatchers.IO and runs [`block`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/with-connection.html). The connection is closed after the block is executed.

```kotlin
inline suspend fun <T> DataSource.withConnection(context: CoroutineContext, crossinline block: suspend (Connection) -> T): T
```

Acquires a JDBC connection and runs [`block`](https://driessamyn.github.io/kapper/api/kapper-coroutines/net.samyn.kapper.coroutines/with-connection.html) on the supplied [`CoroutineContext`](https://kotlinlang.org/api/latest/jvm/stdlib/kotlin-stdlib/kotlin.coroutines/-coroutine-context). The connection is closed after the block is executed.
