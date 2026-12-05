package net.samyn.kapper

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.sql.DriverManager

class TypeMatrixTest {
    @Test
    fun `documented scalar targets map from SQLite columns`() {
        val cases =
            requireNotNull(
                javaClass.getResource("/sqlite-type-mappings.tsv"),
            ).readText().lineSequence().drop(1).filter(String::isNotBlank)
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            for (line in cases) {
                val (sqlType, target, literal) = line.split('\t')
                val clazz = if (target == "byte[]") ByteArray::class.java else Class.forName(target)
                connection.execute("CREATE TABLE example(value $sqlType)")
                connection.createStatement().use { it.executeUpdate("INSERT INTO example VALUES ($literal)") }
                clazz.isInstance(connection.queryScalar(clazz.kotlin, "SELECT value FROM example").single()) shouldBe true
                connection.execute("DROP TABLE example")
            }
        }
    }
}
