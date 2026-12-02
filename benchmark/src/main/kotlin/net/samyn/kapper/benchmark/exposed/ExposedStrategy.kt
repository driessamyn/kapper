package net.samyn.kapper.benchmark.exposed

import net.samyn.kapper.benchmark.BenchmarkStrategy
import net.samyn.kapper.benchmark.ISuperHero
import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.javatime.datetime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.sql.Connection
import java.time.LocalDateTime
import java.util.UUID

class ExposedStrategy(private val cachedConnection: Connection) : BenchmarkStrategy, AutoCloseable {
    data class SuperHero(override val id: UUID, override val name: String, override val email: String, override val age: Int?) : ISuperHero

    data class SuperHeroBattle(val superhero: String, val villain: String, val date: LocalDateTime)

    private val sqlite = cachedConnection.metaData.url.startsWith("jdbc:sqlite:")
    private val heroes = Heroes(sqlite)
    private val villains = Villains(sqlite)
    private val battles = Battles(sqlite)
    private val database =
        Database.connect(
            getNewConnection = {
                object : Connection by cachedConnection {
                    // The benchmark fixture owns the physical connection.
                    override fun close() = Unit
                }
            },
            databaseConfig = DatabaseConfig { defaultMaxAttempts = 1 },
        )

    override fun close() = TransactionManager.closeAndUnregister(database)

    private fun <T> inTransaction(
        connection: Connection,
        block: JdbcTransaction.() -> T,
    ): T {
        require(connection === cachedConnection)
        return transaction(db = database, statement = block)
    }

    override fun findHeroById(
        connection: Connection,
        id: UUID,
    ): SuperHero? =
        inTransaction(connection) {
            heroes.selectAll().where { heroes.id eq id }.singleOrNull()?.let(heroes::toDomain)
        }

    override fun find100Heroes(connection: Connection): List<SuperHero> =
        inTransaction(connection) {
            heroes.selectAll().limit(100).map(heroes::toDomain)
        }

    override fun insertNewHero(
        connection: Connection,
        id: UUID,
        name: String,
        email: String,
        age: Int,
    ) {
        inTransaction(connection) {
            heroes.insert {
                it[heroes.id] = id
                it[heroes.name] = name
                it[heroes.email] = email
                it[heroes.age] = age
            }
        }
    }

    override fun changeHero(
        connection: Connection,
        id: UUID,
        name: String,
        email: String,
        age: Int,
    ) {
        inTransaction(connection) {
            heroes.update({ heroes.id eq id }) {
                it[heroes.name] = name
                it[heroes.email] = email
                it[heroes.age] = age
            }
        }
    }

    override fun findHeroBattles(
        connection: Connection,
        heroId: UUID,
    ): List<SuperHeroBattle> =
        inTransaction(connection) {
            heroes
                .join(battles, JoinType.INNER, heroes.id, battles.heroId)
                .join(villains, JoinType.INNER, battles.villainId, villains.id)
                .select(heroes.name, villains.name, battles.date)
                .where { heroes.id eq heroId }
                .map { SuperHeroBattle(it[heroes.name], it[villains.name], it[battles.date]) }
        }

    override fun insertManyHeroes(connection: Connection) {
        inTransaction(connection) {
            heroes.batchInsert(1..100, shouldReturnGeneratedValues = false) { index ->
                this[heroes.id] = UUID.randomUUID()
                this[heroes.name] = "Hero$index"
                this[heroes.email] = "hero$index@example.com"
                this[heroes.age] = 20 + (index % 30)
            }
        }
    }

    private class Heroes(sqlite: Boolean) : Table("super_heroes") {
        val id = fixtureUuid("id", sqlite)
        val name = varchar("name", 100)
        val email = varchar("email", 100)
        val age = integer("age").nullable()

        override val primaryKey = PrimaryKey(id)

        fun toDomain(row: ResultRow) = SuperHero(row[id], row[name], row[email], row[age])
    }

    private class Villains(sqlite: Boolean) : Table("villains") {
        val id = fixtureUuid("id", sqlite)
        val name = varchar("name", 100)

        override val primaryKey = PrimaryKey(id)
    }

    private class Battles(sqlite: Boolean) : Table("battles") {
        val heroId = fixtureUuid("super_hero_id", sqlite)
        val villainId = fixtureUuid("villain_id", sqlite)
        val date = datetime("battle_date")
    }

    private companion object {
        // The SQLite JDBC driver seeds UUIDs as text, while PostgreSQL uses its native UUID type.
        fun Table.fixtureUuid(
            name: String,
            sqlite: Boolean,
        ) = if (sqlite) varchar(name, 36).transform(wrap = UUID::fromString, unwrap = UUID::toString) else javaUUID(name)
    }
}
