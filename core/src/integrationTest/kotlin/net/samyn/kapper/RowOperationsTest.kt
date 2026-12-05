package net.samyn.kapper

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.sql.ResultSet

class RowOperationsTest {
    @Test
    fun `generated keys and chunked writes are readable as rows`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.execute("CREATE TABLE items(id INTEGER PRIMARY KEY, name TEXT)")
            connection.executeGeneratedKeys("INSERT INTO items(name) VALUES (:name)", "name" to "first") {
                it.resultSet.getLong(1)
            } shouldBe listOf(1L)
            connection.executeAll("INSERT INTO items(name) VALUES (:name)", listOf("a", "b", "c"), 2, "name" to { it }).toList() shouldBe
                listOf(1L, 1L, 1L)
            connection.queryRows("SELECT name FROM items ORDER BY id") { it["name"] as String }.size shouldBe 4
            lateinit var cursor: ResultSet
            var reads = 0
            connection.withQuerySequence("SELECT name FROM items ORDER BY id", mapper = {
                cursor = it.resultSet
                reads++
                cursor.getString(1)
            }) { it.first() } shouldBe "first"
            reads shouldBe 1
            cursor.isClosed shouldBe true
        }
    }
}
