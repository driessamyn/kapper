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
                val (sqlType, target, literal, expected) = line.split('\t')
                val clazz = if (target == "byte[]") ByteArray::class.java else Class.forName(target)
                connection.execute("CREATE TABLE example(value $sqlType)")
                connection.createStatement().use { it.executeUpdate("INSERT INTO example VALUES ($literal)") }
                val value = connection.queryScalar(clazz.kotlin, "SELECT value FROM example").single()
                clazz.isInstance(value) shouldBe true
                (if (value is ByteArray) value.toHexString() else value.toString()) shouldBe expected
                connection.execute("DROP TABLE example")
            }
        }
    }
}
