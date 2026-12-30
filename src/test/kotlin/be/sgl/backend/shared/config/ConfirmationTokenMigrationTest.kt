package be.sgl.backend.shared.config

import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.MariaDBContainer

@IntegrationTest
class ConfirmationTokenMigrationTest {

    @Autowired
    private lateinit var container: MariaDBContainer<*>

    private val jdbc by lazy { JdbcTemplate(rootDataSource(DATABASE)) }

    @BeforeEach
    fun createDatabaseBeforeTokens() {
        dropDatabase()
        JdbcTemplate(rootDataSource("")).execute("create database $DATABASE")
        migrateTo("5")
    }

    @AfterEach
    fun dropDatabase() {
        JdbcTemplate(rootDataSource("")).execute("drop database if exists $DATABASE")
    }

    @ParameterizedTest
    @ValueSource(strings = ["membership", "activity_registration", "event_registration"])
    fun `should give every existing row its own token when the column is added`(table: String) {
        // given
        val completedColumn = if (table == "membership") "" else ", completed"
        val completedValue = if (table == "membership") "" else ", false"
        repeat(ROWS) { jdbc.update("insert into $table (version, paid, price$completedColumn) values (0, true, 10.0$completedValue)") }

        // when
        migrateTo("6")

        // then
        val tokens = jdbc.queryForList("select confirmation_token from $table", String::class.java)
        assertThat(tokens).hasSize(ROWS).doesNotContainNull().doesNotHaveDuplicates()
    }

    private fun migrateTo(version: String) {
        Flyway.configure().dataSource(rootDataSource(DATABASE)).target(version).load().migrate()
    }

    private fun rootDataSource(database: String) = DriverManagerDataSource(
        "jdbc:mariadb://${container.host}:${container.getMappedPort(3306)}/$database",
        "root",
        container.password
    )

    companion object {
        private const val DATABASE = "confirmation_token_migration"
        private const val ROWS = 3
    }
}
