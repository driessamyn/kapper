@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package net.samyn.kapper

import io.kotest.matchers.shouldBe
import io.mockk.mockk
import io.mockk.verify
import net.samyn.kapper.internal.autoConverter
import net.samyn.kapper.internal.automapper.setParameter
import org.junit.jupiter.api.Test
import java.sql.PreparedStatement
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

class KotlinUuidTest {
    @Test
    fun `native and text UUIDs map to Kotlin UUID`() {
        val uuid = Uuid.random()
        autoConverter.convert(uuid.toJavaUuid(), Uuid::class.java) shouldBe uuid
        autoConverter.convert(uuid.toString(), Uuid::class.java) shouldBe uuid
    }

    @Test
    fun `Kotlin UUIDs use native and text driver bindings`() {
        val stmt = mockk<PreparedStatement>(relaxed = true)
        val uuid = Uuid.random()
        stmt.setParameter(1, uuid, DbFlavour.MYSQL)
        stmt.setParameter(2, uuid, DbFlavour.POSTGRESQL)
        verify {
            stmt.setString(1, uuid.toString())
            stmt.setObject(2, uuid.toJavaUuid())
        }
    }
}
