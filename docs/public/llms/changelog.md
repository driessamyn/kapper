# Changelog

All notable changes to Kapper. This page is maintained by hand as part of the release flow
(the `build: release <version>` commit updates it).

## 2.1.0

- Self-describing errors: mapping, conversion and parse failures name the target class, the
  columns returned, the driver type and how to fix the mismatch.
- Documentation snippets are compiled by CI, so the examples cannot rot.
- `queryAsFlow` is now cold: an uncollected flow opens no statement or result set.
- `withConnection` acquires and closes the connection on the supplied dispatcher.
- Parsed query templates are cached, `DbFlavour` is resolved once per query, and `querySingle`
  stops reading at two rows.

## 2.0.0

- **Breaking**: `executeReturning` replaces the previous DML returning API, mapping rows from a
  `RETURNING` clause to data classes, records or a custom mapper.
- Argument-object variants of `execute` and `executeAll` accept a DTO plus mapping functions.

## 1.8.0

- SQL array support for PostgreSQL and DuckDB: `List<T>` parameters and result mapping.
- DuckDB added as a supported database; MariaDB added as a compatibility-tested database.

## 1.7.1

- `withTransaction` restores the original `autoCommit` value on the connection.
- Thread-safety fix in date conversion; Java API signature fixes.

## 1.7.0

- `BigDecimal` support for `DECIMAL` and `NUMERIC` SQL types.

## 1.6.0

- `execute` API for passing DTOs to SQL statements directly, using mapping functions to extract
  values from the DTO.
- Reflected objects are cached to speed up data class mapping.

## 1.5.0

- Auto-mapping to Java record classes.
- Column names containing underscores or hyphens map to matching properties.
- Custom mapper classes can be registered per type.

## 1.4.0

- Oracle, MS SQL Server and SQLite support.

## 1.3.0

- Query results as a cold `Flow`, with a configurable fetch size.

## 1.2.0

- **Breaking**: `withTransaction` extension function on `Connection`, and `DataSource.withTransaction`.
  Rollback failures no longer hide the original exception.

## 1.1.0

- Coroutine support: `withConnection` and `queryAsFlow`.

## 1.0.0

- Initial release: `query`, `querySingle`, `execute`, `executeAll` and `withTransaction` as
  extension functions on `java.sql.Connection`, with auto-mapping to Kotlin data classes.
