package net.samyn.kapper.coroutines

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.util.Optional

class OptionalQueryTest {
    enum class Status { ACTIVE }

    @Test
    fun `suspending query preserves optional element type`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            val value = runBlocking { connection.querySingle<Optional<Status>>("SELECT 'active'") }
            value shouldBe Optional.of(Status.ACTIVE)
        }
    }
}
