package net.samyn.kapper.coroutines

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.sql.Connection
import java.sql.PreparedStatement
import java.util.concurrent.Executors

class ExecuteTest {
    @Test
    fun `execute runs blocking work on the supplied dispatcher`() {
        var workerThread: Thread? = null
        val executor =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "execute-thread").also { workerThread = it }
            }
        val dispatcher = executor.asCoroutineDispatcher()
        try {
            val statement = mockk<PreparedStatement>(relaxed = true)
            var captured: Thread? = null
            every { statement.executeUpdate() } answers {
                captured = Thread.currentThread()
                1
            }
            val connection = mockk<Connection>(relaxed = true)
            every { connection.prepareStatement(any()) } returns statement

            val result =
                runBlocking {
                    connection.execute(
                        "UPDATE users SET active = :active WHERE id = :id",
                        "active" to false,
                        "id" to 1,
                        context = dispatcher,
                    )
                }

            result shouldBe 1
            captured shouldBe workerThread
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun `execute runs blocking work on the default dispatcher`() {
        val statement = mockk<PreparedStatement>(relaxed = true)
        val caller = Thread.currentThread()
        var worker: Thread? = null
        every { statement.executeUpdate() } answers {
            worker = Thread.currentThread()
            1
        }
        val connection = mockk<Connection>(relaxed = true)
        every { connection.prepareStatement(any()) } returns statement

        val result =
            runBlocking {
                connection.execute(
                    "UPDATE users SET active = :active WHERE id = :id",
                    "active" to false,
                    "id" to 1,
                )
            }

        result shouldBe 1
        (worker != null && worker !== caller) shouldBe true
    }
}
