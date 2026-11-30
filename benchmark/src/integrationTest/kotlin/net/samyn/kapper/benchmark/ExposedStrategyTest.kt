package net.samyn.kapper.benchmark

import io.kotest.matchers.shouldBe
import net.samyn.kapper.benchmark.exposed.ExposedStrategy
import net.samyn.kapper.benchmark.setup.DatabaseConfig
import net.samyn.kapper.benchmark.setup.PostgreSQLConfig
import net.samyn.kapper.benchmark.setup.SQLiteConfig
import net.samyn.kapper.benchmark.setup.heroId
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.util.UUID

class ExposedStrategyTest {
    @Test
    fun `SQLite uses the shared fixture and connection`() {
        SQLiteConfig(100).use(::verifyStrategy)
    }

    @Test
    @EnabledIfSystemProperty(named = "db", matches = "POSTGRESQL")
    fun `PostgreSQL uses the shared fixture and commits writes`() {
        PostgreSQLConfig(100).use(::verifyStrategy)
    }

    private fun verifyStrategy(config: DatabaseConfig) {
        val connection = config.cachedConnection
        connection.autoCommit shouldBe true
        val fixtureId = heroId(5)
        val date =
            connection.prepareStatement("SELECT battle_date FROM battles WHERE super_hero_id = ?").use { statement ->
                statement.setObject(1, fixtureId)
                statement.executeQuery().use { rows ->
                    rows.next() shouldBe true
                    rows.getTimestamp(1).toLocalDateTime()
                }
            }

        ExposedStrategy(connection).use { strategy ->
            strategy.findHeroById(connection, fixtureId) shouldBe
                ExposedStrategy.SuperHero(fixtureId, "SuperHero5", "hero5@universe.com", 5)
            strategy.find100Heroes(connection).size shouldBe 100
            strategy.findHeroBattles(connection, fixtureId) shouldBe
                listOf(ExposedStrategy.SuperHeroBattle("SuperHero5", "Villain5", date))

            val newId = UUID.randomUUID()
            strategy.findHeroById(connection, newId) shouldBe null
            strategy.insertNewHero(connection, newId, "New Hero", "new@example.com", 30)
            strategy.findHeroById(connection, newId) shouldBe
                ExposedStrategy.SuperHero(newId, "New Hero", "new@example.com", 30)
            strategy.changeHero(connection, newId, "Changed Hero", "changed@example.com", 35)
            strategy.findHeroById(connection, newId) shouldBe
                ExposedStrategy.SuperHero(newId, "Changed Hero", "changed@example.com", 35)
            strategy.insertManyHeroes(connection)
        }

        config.createConnection().use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT COUNT(*) FROM super_heroes").use { rows ->
                    rows.next() shouldBe true
                    rows.getInt(1) shouldBe 202
                }
            }
        }
    }
}
