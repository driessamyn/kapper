---
layout: home

hero:
  name: Kapper
  text: A Fresh Look at ORMs for Kotlin and the JVM
  tagline: SQL is not a problem to be solved - it's a powerful tool to be embraced
  image:
    src: /kapper-logo.png
    alt: Kapper Logo
  actions:
    - theme: brand
      text: Get Started
      link: /guide/
    - theme: alt
      text: View Examples
      link: /examples/
    - theme: alt
      text: See Performance
      link: /performance/

features:
  - icon: ⚡
    title: Lightning Fast
    details: Performance comparable to raw JDBC with the convenience of object mapping. Auto-mapping overhead in the single-digit microsecond range.
  - icon: 🎯
    title: SQL-First Philosophy
    details: Embrace SQL as the best query language. No hidden query generation or magic - what you write is what gets executed.
  - icon: 🔧
    title: Minimal Abstraction
    details: Extension functions on java.sql.Connection. Works alongside existing JDBC code without intrusion or lock-in.
  - icon: 📦
    title: Minimal Dependencies
    details: No framework — just Kotlin's stdlib and reflect, plus SLF4J for logging. No heavyweight framework overhead or complex configuration.
  - icon: 🚀
    title: Modern Kotlin
    details: Idiomatic Kotlin with coroutines support, data class mapping, and Java record compatibility.
  - icon: 🗄️
    title: Database Agnostic
    details: Tested against PostgreSQL, MySQL, SQLite, Oracle, MS SQL Server and DuckDB, with scheduled compatibility runs for six more.
    link: /guide/database-support
  - icon: 🤝
    title: Delightful for humans and agents
    details: SQL-first and free of magic, with errors that explain themselves. An agent gets it right first time as often as you do.
---

Kapper is a lightweight, Dapper-inspired ORM for Kotlin and the JVM. It embraces SQL rather than abstracting it away, and is built for the era when most SQL is written by an agent — delightful for humans and agents alike. When the SQL is already written, a heavyweight framework adds complexity, not value.

## Quick Example

```kotlin
data class SuperHero(val id: UUID, val name: String, val email: String?, val age: Int?)

// Simple query
val heroes = dataSource.connection.use {
    it.query<SuperHero>("SELECT * FROM super_heroes WHERE age > :age", "age" to 30)
}

// Single result
val batman = dataSource.connection.use {
    it.querySingle<SuperHero>(
        "SELECT * FROM super_heroes WHERE name = :name", 
        "name" to "Batman"
    )
}

// Execute statement
dataSource.connection.use {
    it.execute(
        "INSERT INTO super_heroes(id, name, email, age) VALUES(:id, :name, :email, :age)",
        "id" to UUID.randomUUID(),
        "name" to "Wonder Woman",
        "email" to "wonder@dc.com", 
        "age" to 3000
    )
}
```

## Performance That Speaks for Itself

<div class="performance-showcase">
  <img src="/kapper-benchmark.png" alt="Kapper Performance Benchmarks" />
</div>

Kapper consistently outperforms other ORMs while maintaining the simplicity and transparency of SQL.

<style>
.performance-showcase {
  margin: 2rem 0;
  text-align: center;
}

.performance-showcase img {
  max-width: 100%;
  border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.1);
}
</style>