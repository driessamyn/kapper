package net.samyn.kapper.benchmark

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import net.samyn.kapper.benchmark.ktorm.KtormStrategy
import net.samyn.kapper.benchmark.setup.SQLiteConfig
import net.samyn.kapper.benchmark.setup.createTables
import net.samyn.kapper.benchmark.setup.heroId
import net.samyn.kapper.benchmark.setup.insertTestData
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.sql.SQLException

class FixtureConnectionTest {
    @Test
    fun `failed seeding rolls back earlier batches and restores auto commit`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createTables()
            connection.createStatement().use {
                it.execute(
                    """
                    CREATE TRIGGER reject_villain BEFORE INSERT ON villains
                    BEGIN SELECT RAISE(ABORT, 'villain rejected'); END;
                    """.trimIndent(),
                )
            }

            shouldThrow<SQLException> { connection.insertTestData(2, 2) }

            connection.autoCommit shouldBe true
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT COUNT(*) FROM super_heroes").use { rows ->
                    rows.next() shouldBe true
                    rows.getInt(1) shouldBe 0
                }
            }
        }
    }

    @Test
    fun `Ktorm uses the connection passed to each operation`() {
        SQLiteConfig(10).use { first ->
            SQLiteConfig(0).use { second ->
                val strategy = KtormStrategy()
                val id = heroId(10)

                (strategy.findHeroById(first.cachedConnection, id) as ISuperHero).name shouldBe "SuperHero10"
                strategy.findHeroById(second.cachedConnection, id) shouldBe null
                (strategy.findHeroById(first.cachedConnection, id) as ISuperHero).name shouldBe "SuperHero10"
            }
        }
    }
}
