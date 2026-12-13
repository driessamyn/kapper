# Performance Tuning

Get the best performance from Kapper with these optimization strategies.

## Connection Pooling

Always use connection pooling in production:

```kotlin
val dataSource = HikariDataSource().apply {
    jdbcUrl = "jdbc:postgresql://localhost:5432/mydb"
    username = "user"
    password = "password"
    
    // Optimize pool settings
    maximumPoolSize = 10
    minimumIdle = 5
    connectionTimeout = 20000
    idleTimeout = 300000
    maxLifetime = 1200000
}
```

## Query Optimization

### Use Prepared Statements
Kapper binds parameter values through prepared statements, keeping them separate from the SQL text.
Each call creates and closes its statement. Plan reuse and performance depend on the driver and
database configuration.

### Batch Operations
Kapper supports batch updates using the `executeAll` function:

```kotlin
val users = listOf(
    User("Alice", "alice@example.com"),
    User("Bob", "bob@example.com"),
    // ... more users
)

connection.executeAll(
    "INSERT INTO users(name, email) VALUES(:name, :email)",
    users,
    "name" to User::name,
    "email" to User::email,
)
```

## Memory Management

### Close Resources
Kapper closes the statements and result sets it creates. Use `connection.use { }` to close the caller-owned connection.

## Benchmarks

See our comprehensive [performance benchmarks](https://driessamyn.github.io/kapper/performance/) comparing Kapper with other ORMs.

## Next Steps

- [Performance Benchmarks](https://driessamyn.github.io/kapper/performance/) - See how Kapper performs
- [Database Support](https://driessamyn.github.io/kapper/llms/guide/database-support.md) - Database-specific tips
- [API Reference](https://driessamyn.github.io/kapper/llms/api/kapper.md) - Complete API documentation
