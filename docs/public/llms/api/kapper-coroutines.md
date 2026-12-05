# net.samyn.kapper.coroutines
## Functions
### execute

```kotlin
suspend fun Connection.execute(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): Int
```


Execute a SQL statement and return the number of affected rows, on the given dispatcher.

### queryAsFlow

```kotlin
inline fun <T : Any> Connection.queryAsFlow(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): Flow<T>
```


Execute a SQL query and map the results to a Flow of instances of the specified class.

```kotlin
inline fun <T : Any> Connection.queryAsFlow(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>, fetchSize: Int = 1000, context: CoroutineContext = Dispatchers.IO): Flow<T>
```


Execute a SQL query and map the results to a Flow of instances of the specified class with a custom mapper.

### queryFlow

```kotlin
fun <T : Any> queryFlow(connection: Connection, query: Query, args: Map<String, Any?>, fetchSize: Int, mapper: (ResultSet, Map<String, Field>) -> T, sql: String): Flow<T>
```


```kotlin
fun <T : Any> queryFlow(connection: Connection, query: Query, args: Map<String, Any?>, fetchSize: Int, mapper: (ResultSet, Map<String, Field>) -> T, sql: String, context: CoroutineContext = Dispatchers.IO): Flow<T>
```


Builds the Flow behind `queryAsFlow`. The context must contain no Job.

### querySingle

```kotlin
inline suspend fun <T : Any> Connection.querySingle(sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```


Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.

```kotlin
suspend fun <T : Any> Connection.querySingle(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>, context: CoroutineContext = Dispatchers.IO): T?
```


Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found, on the given dispatcher.

### withConnection

```kotlin
inline suspend fun <T> DataSource.withConnection(crossinline block: suspend (Connection) -> T): T
```


create a DB connection and execute query/queries using the `Dispatchers.IO` CoroutineScope. The connection is closed after the block is executed.

```kotlin
inline suspend fun <T> DataSource.withConnection(context: CoroutineContext, crossinline block: suspend (Connection) -> T): T
```


create a DB connection and execute query/queries using the given CoroutineScope. The connection is closed after the block is executed.
