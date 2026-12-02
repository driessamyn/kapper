package net.samyn.kapper.benchmark.setup

import net.samyn.kapper.withTransaction
import java.sql.Connection
import java.util.UUID
import kotlin.math.min

fun Connection.createTables() {
    this.createStatement().execute(
        """
        CREATE TABLE IF NOT EXISTS super_heroes (
            id UUID NOT NULL PRIMARY KEY,
            name VARCHAR(100) NOT NULL,
            email VARCHAR(100) NOT NULL,
            age INT
        );
        """.trimIndent(),
    )
    this.createStatement().execute(
        """
        CREATE TABLE IF NOT EXISTS villains (
            id UUID NOT NULL PRIMARY KEY,
            name VARCHAR(100) NOT NULL
         );
        """.trimIndent(),
    )
    this.createStatement().execute(
        """
        CREATE TABLE IF NOT EXISTS battles (
            super_hero_id UUID NOT NULL,
            villain_id UUID NOT NULL,
            battle_date TIMESTAMP NOT NULL,
            updated_ts TIMESTAMP NOT NULL,
            PRIMARY KEY (super_hero_id, villain_id, battle_date),
        
            CONSTRAINT fk_super_hero FOREIGN KEY (super_hero_id)
                    REFERENCES super_heroes(id),
            CONSTRAINT fk_villains FOREIGN KEY (villain_id)
                    REFERENCES villains(id)
        );
        """.trimIndent(),
    )
}

fun Connection.insertTestData(
    nHeroes: Int,
    nVillains: Int,
) = withTransaction {
    prepareStatement(
        """
        INSERT INTO super_heroes (id, name, email, age) VALUES
        (?, ?, ?, ?);
        """.trimIndent(),
    ).use { statement ->
        (0..nHeroes).forEach {
            statement.setObject(1, heroId(it))
            statement.setString(2, "SuperHero$it")
            statement.setString(3, "hero$it@universe.com")
            statement.setInt(4, it)
            statement.addBatch()
        }
        statement.executeBatch()
    }
    prepareStatement(
        """
        INSERT INTO villains (id, name) VALUES
        (?, ?);
        """.trimIndent(),
    ).use { statement ->
        (0..nVillains).forEach {
            statement.setObject(1, villainId(it))
            statement.setString(2, "Villain$it")
            statement.addBatch()
        }
        statement.executeBatch()
    }
    prepareStatement(
        """
        INSERT INTO battles (super_hero_id, villain_id, battle_date, updated_ts) VALUES
        (?, ?, ?, ?);
        """.trimIndent(),
    ).use { statement ->
        (0..min(nHeroes, nVillains)).forEach {
            statement.setObject(1, heroId(it))
            statement.setObject(2, villainId(it))
            statement.setDate(3, java.sql.Date(it * 1000L * 60 * 60 * 24))
            statement.setTimestamp(4, java.sql.Timestamp(System.currentTimeMillis()))
            statement.addBatch()
        }
        statement.executeBatch()
    }
}

fun heroId(i: Int): UUID = UUID.nameUUIDFromBytes("1$i".toByteArray())

fun villainId(i: Int): UUID = UUID.nameUUIDFromBytes("2$i".toByteArray())
