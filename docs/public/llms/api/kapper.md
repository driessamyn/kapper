# ArgMapper

```kotlin
typealias ArgMapper<T> = Pair<String, (T) -> Any?>
```

Type alias for mapping functions from an object to SQL parameter values.

# Args

```kotlin
typealias Args = Map<String, Any?>
```

# ConverterRegistry

```kotlin
class ConverterRegistry
```

Thread-safe registry of application converters. A converter may be scoped to a database type name (case-insensitive) on reads. Writes look up converters by the runtime class.

## Constructors
### ConverterRegistry

```kotlin
constructor()
```

## Functions
### clear

```kotlin
fun clear()
```

Removes the user converters. Built-in conversions remain available.

### get

```kotlin
fun <T : Any> get(type: Class<T>): Converter<T>?
```

```kotlin
fun <T : Any> get(type: KClass<T>): Converter<T>?
```

### register

```kotlin
@JvmOverloads
fun <T : Any> register(type: Class<T>, converter: Converter<T>, jdbcTypeName: String? = null)
```

Registers or replaces the converter for [`type`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/-converter-registry/register.html).

```kotlin
fun <T : Any> register(type: KClass<T>, converter: Converter<T>, jdbcTypeName: String? = null)
```

### unregister

```kotlin
fun unregister(type: Class<*>): Boolean
```

Returns whether a user converter was removed.

```kotlin
fun unregister(type: KClass<*>): Boolean
```

# Converter

```kotlin
interface Converter<T : Any>
```

Converts between a non-null JDBC value and an application value. SQL NULL handling belongs to Kapper. [`write`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/-converter/write.html) must return a value suitable for JDBC parameter binding.

## Functions
### read

```kotlin
abstract fun read(value: Any): T
```

### write

```kotlin
abstract fun write(value: T): Any
```

# DUCKDB

```kotlin
DUCKDB
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# FIREBIRD

```kotlin
FIREBIRD
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# MSSQLSERVER

```kotlin
MSSQLSERVER
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# MYSQL

```kotlin
MYSQL
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# ORACLE

```kotlin
ORACLE
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# POSTGRESQL

```kotlin
POSTGRESQL
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# SQLITE

```kotlin
SQLITE
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# UNKNOWN

```kotlin
UNKNOWN
```

## Properties
### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

# DbFlavour

```kotlin
enum DbFlavour : Enum<DbFlavour>
```

## Entries
### POSTGRESQL

```kotlin
POSTGRESQL
```

### MYSQL

```kotlin
MYSQL
```

### SQLITE

```kotlin
SQLITE
```

### ORACLE

```kotlin
ORACLE
```

### MSSQLSERVER

```kotlin
MSSQLSERVER
```

### DUCKDB

```kotlin
DUCKDB
```

### FIREBIRD

```kotlin
FIREBIRD
```

### UNKNOWN

```kotlin
UNKNOWN
```

## Properties
### entries

```kotlin
val entries: EnumEntries<DbFlavour>
```

Returns a representation of an immutable list of all enum entries, in the order they're declared.

### name

```kotlin
val name: String
```

### ordinal

```kotlin
val ordinal: Int
```

## Functions
### valueOf

```kotlin
fun valueOf(value: String): DbFlavour
```

Returns the enum constant of this type with the specified name. The string must match exactly an identifier used to declare an enum constant in this type. (Extraneous whitespace characters are not permitted.)

### values

```kotlin
fun values(): Array<DbFlavour>
```

Returns an array containing the constants of this enum type, in the order they're declared.

# Field

```kotlin
data class Field(val columnIndex: Int, val type: JDBCType, val typeName: String, val dbFlavour: DbFlavour)
```

Represents a field in a DB row.

#### Parameters

columnIndex

:   index of the column.

type

:   JDBCType

typeName

:   of the DB type as returned by the JDBC driver.

dbFlavour

:   the database flavour.

## Constructors
### Field

```kotlin
constructor(columnIndex: Int, type: JDBCType, typeName: String, dbFlavour: DbFlavour)
```

## Properties
### columnIndex

```kotlin
val columnIndex: Int
```

### dbFlavour

```kotlin
val dbFlavour: DbFlavour
```

### type

```kotlin
val type: JDBCType
```

### typeName

```kotlin
val typeName: String
```

# KapperMappingException

```kotlin
class KapperMappingException(message: String, cause: Throwable? = null) : RuntimeException
```

## Constructors
### KapperMappingException

```kotlin
constructor(message: String, cause: Throwable? = null)
```

## Properties
### cause

```kotlin
open val cause: Throwable?
```

### message

```kotlin
open val message: String?
```

## Functions
### addSuppressed

```kotlin
fun addSuppressed(p0: Throwable)
```

### fillInStackTrace

```kotlin
open fun fillInStackTrace(): Throwable
```

### getLocalizedMessage

```kotlin
open fun getLocalizedMessage(): String
```

### getStackTrace

```kotlin
open fun getStackTrace(): Array<StackTraceElement>
```

### getSuppressed

```kotlin
fun getSuppressed(): Array<Throwable>
```

### initCause

```kotlin
open fun initCause(p0: Throwable): Throwable
```

### printStackTrace

```kotlin
open fun printStackTrace()
```

```kotlin
open fun printStackTrace(p0: PrintStream)
```

```kotlin
open fun printStackTrace(p0: PrintWriter)
```

### setStackTrace

```kotlin
open fun setStackTrace(p0: Array<StackTraceElement>)
```

# KapperParseException

```kotlin
class KapperParseException(message: String, cause: Throwable? = null) : RuntimeException
```

## Constructors
### KapperParseException

```kotlin
constructor(message: String, cause: Throwable? = null)
```

## Properties
### cause

```kotlin
open val cause: Throwable?
```

### message

```kotlin
open val message: String?
```

## Functions
### addSuppressed

```kotlin
fun addSuppressed(p0: Throwable)
```

### fillInStackTrace

```kotlin
open fun fillInStackTrace(): Throwable
```

### getLocalizedMessage

```kotlin
open fun getLocalizedMessage(): String
```

### getStackTrace

```kotlin
open fun getStackTrace(): Array<StackTraceElement>
```

### getSuppressed

```kotlin
fun getSuppressed(): Array<Throwable>
```

### initCause

```kotlin
open fun initCause(p0: Throwable): Throwable
```

### printStackTrace

```kotlin
open fun printStackTrace()
```

```kotlin
open fun printStackTrace(p0: PrintStream)
```

```kotlin
open fun printStackTrace(p0: PrintWriter)
```

### setStackTrace

```kotlin
open fun setStackTrace(p0: Array<StackTraceElement>)
```

# KapperQueryException

```kotlin
class KapperQueryException(message: String, cause: Throwable? = null) : RuntimeException
```

## Constructors
### KapperQueryException

```kotlin
constructor(message: String, cause: Throwable? = null)
```

## Properties
### cause

```kotlin
open val cause: Throwable?
```

### message

```kotlin
open val message: String?
```

## Functions
### addSuppressed

```kotlin
fun addSuppressed(p0: Throwable)
```

### fillInStackTrace

```kotlin
open fun fillInStackTrace(): Throwable
```

### getLocalizedMessage

```kotlin
open fun getLocalizedMessage(): String
```

### getStackTrace

```kotlin
open fun getStackTrace(): Array<StackTraceElement>
```

### getSuppressed

```kotlin
fun getSuppressed(): Array<Throwable>
```

### initCause

```kotlin
open fun initCause(p0: Throwable): Throwable
```

### printStackTrace

```kotlin
open fun printStackTrace()
```

```kotlin
open fun printStackTrace(p0: PrintStream)
```

```kotlin
open fun printStackTrace(p0: PrintWriter)
```

### setStackTrace

```kotlin
open fun setStackTrace(p0: Array<StackTraceElement>)
```

# KapperResultException

```kotlin
class KapperResultException(message: String, cause: Throwable? = null) : RuntimeException
```

## Constructors
### KapperResultException

```kotlin
constructor(message: String, cause: Throwable? = null)
```

## Properties
### cause

```kotlin
open val cause: Throwable?
```

### message

```kotlin
open val message: String?
```

## Functions
### addSuppressed

```kotlin
fun addSuppressed(p0: Throwable)
```

### fillInStackTrace

```kotlin
open fun fillInStackTrace(): Throwable
```

### getLocalizedMessage

```kotlin
open fun getLocalizedMessage(): String
```

### getStackTrace

```kotlin
open fun getStackTrace(): Array<StackTraceElement>
```

### getSuppressed

```kotlin
fun getSuppressed(): Array<Throwable>
```

### initCause

```kotlin
open fun initCause(p0: Throwable): Throwable
```

### printStackTrace

```kotlin
open fun printStackTrace()
```

```kotlin
open fun printStackTrace(p0: PrintStream)
```

```kotlin
open fun printStackTrace(p0: PrintWriter)
```

### setStackTrace

```kotlin
open fun setStackTrace(p0: Array<StackTraceElement>)
```

# KapperUnsupportedOperationException

```kotlin
class KapperUnsupportedOperationException(message: String, cause: Throwable? = null) : RuntimeException
```

## Constructors
### KapperUnsupportedOperationException

```kotlin
constructor(message: String, cause: Throwable? = null)
```

## Properties
### cause

```kotlin
open val cause: Throwable?
```

### message

```kotlin
open val message: String?
```

## Functions
### addSuppressed

```kotlin
fun addSuppressed(p0: Throwable)
```

### fillInStackTrace

```kotlin
open fun fillInStackTrace(): Throwable
```

### getLocalizedMessage

```kotlin
open fun getLocalizedMessage(): String
```

### getStackTrace

```kotlin
open fun getStackTrace(): Array<StackTraceElement>
```

### getSuppressed

```kotlin
fun getSuppressed(): Array<Throwable>
```

### initCause

```kotlin
open fun initCause(p0: Throwable): Throwable
```

### printStackTrace

```kotlin
open fun printStackTrace()
```

```kotlin
open fun printStackTrace(p0: PrintStream)
```

```kotlin
open fun printStackTrace(p0: PrintWriter)
```

### setStackTrace

```kotlin
open fun setStackTrace(p0: Array<StackTraceElement>)
```

# Companion

```kotlin
object Companion
```

## Properties
### converterRegistry

```kotlin
val converterRegistry: ConverterRegistry
```

Converters used by the singleton and the Connection extension functions.

### instance

```kotlin
@JvmStatic
val instance: Kapper
```

Singleton instance of the Kapper.

### mapperRegistry

```kotlin
@JvmStatic
val mapperRegistry: MapperRegistry
```

## Functions
### createInstance

```kotlin
@JvmStatic
fun createInstance(): Kapper
```

Create a new instance of the Kapper.

```kotlin
@JvmStatic
@JvmOverloads
fun createInstance(strict: Boolean, converterRegistry: ConverterRegistry = ConverterRegistry()): Kapper
```

Creates an isolated instance using the given converters and validation settings.

# Kapper

```kotlin
interface Kapper
```

Kapper API interface for executing SQL statements and queries. Used in cases where the extension methods cannot be used or are not preferred.

## Types
### Companion

```kotlin
object Companion
```

## Properties
### converterRegistry

```kotlin
open val converterRegistry: ConverterRegistry
```

The converter registry for this instance.

## Functions
### execute

```kotlin
abstract fun execute(connection: Connection, sql: String, args: Args): Int
```

Execute a SQL statement and return the number of affected rows.

```kotlin
abstract fun <T : Any> execute(clazz: Class<T>, connection: Connection, sql: String, obj: T, args: Map<String, (T) -> Any?>): Int
```

Execute a SQL statement using an object and argument mapper functions to specify the query arguments.

### executeAll

```kotlin
abstract fun <T : Any> executeAll(clazz: Class<T>, connection: Connection, sql: String, objects: Iterable<T>, args: Map<String, (T) -> Any?>): IntArray
```

Execute a SQL statement using an object and argument mapper functions to specify the query arguments.

### executeReturning

```kotlin
open fun <T : Any> executeReturning(clazz: Class<T>, connection: Connection, sql: String, args: Args): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.

```kotlin
open fun <R : Any, A : Any> executeReturning(clazz: Class<R>, connection: Connection, sql: String, obj: A, args: Map<String, (A) -> Any?>): List<R>
```

Execute a SQL statement with a RETURNING clause using an object and argument mapper functions, and map the results to a list of instances of the specified class.

```kotlin
abstract fun <T : Any> executeReturning(clazz: Class<T>, connection: Connection, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, args: Args): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.

```kotlin
abstract fun <R : Any, A : Any> executeReturning(clazz: Class<R>, connection: Connection, sql: String, mapper: (ResultSet, Map<String, Field>) -> R, obj: A, args: Map<String, (A) -> Any?>): List<R>
```

Execute a SQL statement with a RETURNING clause using an object and argument mapper functions, and map the results to a list of instances of the specified class.

### query

```kotlin
open fun <T : Any> query(clazz: Class<T>, connection: Connection, sql: String, args: Args): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class.

```kotlin
abstract fun <T : Any> query(clazz: Class<T>, connection: Connection, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, args: Args): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class.

### querySingle

```kotlin
open fun <T : Any> querySingle(clazz: Class<T>, connection: Connection, sql: String, args: Map<String, Any?>): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.

```kotlin
abstract fun <T : Any> querySingle(clazz: Class<T>, connection: Connection, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, args: Args): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.

# MapperRegistry

```kotlin
class MapperRegistry
```

A registry for mappers.

This registry allows for custom mappers to registered for specific classes. When no custom mapper is found, Kapper will default to its auto-mapper.

Custom mappers can be used when the auto-mapper is available for the target class or types, or when a marginal performance improvement is sought by avoiding reflection used by the auto-mappers.

## Constructors
### MapperRegistry

```kotlin
constructor()
```

## Functions
### get

```kotlin
fun <T : Any> get(clazz: Class<T>): Mapper<T>
```

Retrieves a mapper for a specific class.

### register

```kotlin
inline fun <T : Any> register(mapper: Mapper<T>)
```

Registers a mapper for a specific class.

```kotlin
fun <T : Any> register(clazz: Class<T>, mapper: Mapper<T>)
```

Registers a mapper for a specific class.

### registerIfAbsent

```kotlin
inline fun <T : Any> registerIfAbsent(mapper: Mapper<T>)
```

Registers a mapper for a specific class if no mapper is already registered.

```kotlin
fun <T : Any> registerIfAbsent(clazz: Class<T>, mapper: Mapper<T>)
```

Registers a mapper for a specific class if no mapper is already registered.

# Mapper

```kotlin
fun interface Mapper<T : Any>
```

#### Inheritors

## Functions
### createInstance

```kotlin
abstract fun createInstance(resultSet: ResultSet, fields: Map<String, Field>): T
```

# Row

```kotlin
class Row
```

A view of the current JDBC row. Read its values before the mapper returns.

## Properties
### resultSet

```kotlin
val resultSet: ResultSet
```

## Functions
### get

```kotlin
operator fun get(label: String): Any?
```

```kotlin
fun <T> get(label: String, type: Class<T>): T?
```

# net.samyn.kapper
## Types
### ArgMapper

```kotlin
typealias ArgMapper<T> = Pair<String, (T) -> Any?>
```

Type alias for mapping functions from an object to SQL parameter values.

### Args

```kotlin
typealias Args = Map<String, Any?>
```

### Converter

```kotlin
interface Converter<T : Any>
```

Converts between a non-null JDBC value and an application value. SQL NULL handling belongs to Kapper. [`write`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/-converter/write.html) must return a value suitable for JDBC parameter binding.

### ConverterRegistry

```kotlin
class ConverterRegistry
```

Thread-safe registry of application converters. A converter may be scoped to a database type name (case-insensitive) on reads. Writes look up converters by the runtime class.

### DbFlavour

```kotlin
enum DbFlavour : Enum<DbFlavour>
```

### Field

```kotlin
data class Field(val columnIndex: Int, val type: JDBCType, val typeName: String, val dbFlavour: DbFlavour)
```

Represents a field in a DB row.

### Kapper

```kotlin
interface Kapper
```

Kapper API interface for executing SQL statements and queries. Used in cases where the extension methods cannot be used or are not preferred.

### KapperMappingException

```kotlin
class KapperMappingException(message: String, cause: Throwable? = null) : RuntimeException
```

### KapperParseException

```kotlin
class KapperParseException(message: String, cause: Throwable? = null) : RuntimeException
```

### KapperQueryException

```kotlin
class KapperQueryException(message: String, cause: Throwable? = null) : RuntimeException
```

### KapperResultException

```kotlin
class KapperResultException(message: String, cause: Throwable? = null) : RuntimeException
```

### KapperUnsupportedOperationException

```kotlin
class KapperUnsupportedOperationException(message: String, cause: Throwable? = null) : RuntimeException
```

### Mapper

```kotlin
fun interface Mapper<T : Any>
```

### MapperRegistry

```kotlin
class MapperRegistry
```

A registry for mappers.

### Row

```kotlin
class Row
```

A view of the current JDBC row. Read its values before the mapper returns.

## Functions
### execute

```kotlin
fun Connection.execute(sql: String, vararg args: Pair<String, Any?>): Int
```

Execute a SQL statement and return the number of affected rows.

```kotlin
inline fun <T : Any> Connection.execute(sql: String, obj: T, vararg args: ArgMapper<T>): Int
```

Execute a SQL statement using an object and argument mapper functions to specify the query arguments.

### executeAll

```kotlin
inline fun <T : Any> Connection.executeAll(sql: String, objects: Iterable<T>, vararg args: ArgMapper<T>): IntArray
```

Execute a Batch of SQL statement using a collection of objects and argument mapper functions to specify the query arguments.

```kotlin
fun <T : Any> Connection.executeAll(sql: String, objects: Iterable<T>, batchSize: Int, vararg args: ArgMapper<T>): LongArray
```

Executes batches of at most [`batchSize`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/execute-all.html) elements and returns the JDBC counts in input order.

### executeGeneratedKeys

```kotlin
fun <T : Any> Connection.executeGeneratedKeys(sql: String, vararg args: Pair<String, Any?>, mapper: (Row) -> T): List<T>
```

Executes an insert using the JDBC driver's generated-keys result set.

### executeReturning

```kotlin
inline fun <T : Any> Connection.executeReturning(sql: String, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.

```kotlin
inline fun <R : Any, A : Any> Connection.executeReturning(sql: String, obj: A, vararg args: ArgMapper<A>): List<R>
```

Execute a SQL statement with a RETURNING clause using an object and argument mapper functions, and map the results to a list of instances of the specified class.

```kotlin
inline fun <T : Any> Connection.executeReturning(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class with a custom mapper.

```kotlin
fun <T : Any> Connection.executeReturning(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class.

```kotlin
inline fun <R : Any, A : Any> Connection.executeReturning(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> R, obj: A, vararg args: ArgMapper<A>): List<R>
```

Execute a SQL statement with a RETURNING clause using an object, argument mapper functions, and a custom result mapper.

```kotlin
fun <T : Any> Connection.executeReturning(clazz: KClass<T>, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, args: Map<String, Any?>): List<T>
```

Execute a SQL statement with a RETURNING clause and map the results to a list of instances of the specified class with a custom mapper.

### query

```kotlin
inline fun <T : Any> Connection.query(sql: String, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class.

```kotlin
inline fun <T : Any> Connection.query(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class with a custom mapper.

```kotlin
fun <T : Any> Connection.query(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class.

```kotlin
fun <T : Any> Connection.query(clazz: KClass<T>, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, args: Map<String, Any?>): List<T>
```

Execute a SQL query and map the results to a list of instances of the specified class with a custom mapper.

### queryRows

```kotlin
fun <T : Any> Connection.queryRows(sql: String, vararg args: Pair<String, Any?>, mapper: (Row) -> T): List<T>
```

Maps each row through a lightweight JDBC view.

### queryScalar

```kotlin
inline fun <T : Any> Connection.queryScalar(sql: String, vararg args: Pair<String, Any?>): List<T>
```

Maps every row of a single-column result to [`T`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/query-scalar.html). SQL NULL maps to an empty [`java.util.Optional`](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/Optional) for optional targets and raises a mapping error for other scalar targets.

```kotlin
fun <T : Any> Connection.queryScalar(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>): List<T>
```

Maps every row of a single-column result to [`T`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/query-scalar.html).

### querySingle

```kotlin
inline fun <T : Any> Connection.querySingle(sql: String, vararg args: Pair<String, Any?>): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or `null` if no results are found.

```kotlin
inline fun <T : Any> Connection.querySingle(sql: String, noinline mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>): T?
```

Execute a SQL query and map the result to a single instance of the specified class using a custom mapper or null if no results are found.

```kotlin
fun <T : Any> Connection.querySingle(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.

```kotlin
fun <T : Any> Connection.querySingle(clazz: KClass<T>, sql: String, mapper: (ResultSet, Map<String, Field>) -> T, vararg args: Pair<String, Any?>): T?
```

Execute a SQL query and map the result to a single instance of the specified class, or null of no results found.

### querySingleValue

```kotlin
inline fun <T : Any> Connection.querySingleValue(sql: String, vararg args: Pair<String, Any?>): T?
```

Maps a single-column result to [`T`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/query-single-value.html), returning null for no rows and throwing [`KapperResultException`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/-kapper-result-exception/) if more than one row matches.

```kotlin
fun <T : Any> Connection.querySingleValue(clazz: KClass<T>, sql: String, vararg args: Pair<String, Any?>): T?
```

Maps a single-column result to [`T`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/query-single-value.html), returning null for no rows and throwing [`KapperResultException`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/-kapper-result-exception/) if more than one row matches.

### withQuerySequence

```kotlin
fun <T : Any, R> Connection.withQuerySequence(sql: String, vararg args: Pair<String, Any?>, mapper: (Row) -> T, consume: (Sequence<T>) -> R): R
```

Consume the lazy sequence inside [`consume`](https://driessamyn.github.io/kapper/api/kapper/net.samyn.kapper/with-query-sequence.html). Returning or throwing closes the cursor and statement.

```kotlin
fun <T : Any, R> Connection.withQuerySequence(sql: String, vararg args: Pair<String, Any?>, fetchSize: Int, mapper: (Row) -> T, consume: (Sequence<T>) -> R): R
```

Consume rows with a driver fetch-size hint. PostgreSQL requires an open transaction with auto-commit disabled to fetch through a cursor.

### withTransaction

```kotlin
inline fun Connection.withTransaction(block: Connection.() -> Unit)
```

Execute a block of code within a DB transaction. Attempt to commit the transaction and roll back in case of an exception.

```kotlin
inline fun DataSource.withTransaction(block: (Connection) -> Unit)
```

Execute a block of code within a DB transaction. Attempt to commit the transaction and roll back in case of an exception. The function will create a new connection from the data source and ensure it is closed when the code block completes
