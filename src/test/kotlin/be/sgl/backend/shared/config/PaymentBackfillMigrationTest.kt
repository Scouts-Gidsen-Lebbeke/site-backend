package be.sgl.backend.shared.config

import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.flywaydb.core.api.FlywayException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.jdbc.datasource.SingleConnectionDataSource
import org.testcontainers.containers.MariaDBContainer

@IntegrationTest
class PaymentBackfillMigrationTest {

    @Autowired
    private lateinit var container: MariaDBContainer<*>

    private lateinit var jdbc: JdbcTemplate
    private lateinit var seedSource: SingleConnectionDataSource
    private lateinit var flyway: Flyway

    @BeforeEach
    fun createDatabaseAtBaseline() {
        val root = rootDataSource(null)
        JdbcTemplate(root).execute("drop database if exists $DATABASE")
        JdbcTemplate(root).execute("create database $DATABASE")
        val dataSource = SingleConnectionDataSource(rootDataSource(DATABASE).connection, true)
        seedSource = dataSource
        jdbc = JdbcTemplate(dataSource)
        flyway = Flyway.configure().dataSource(dataSource).target("1").load()
        flyway.migrate()
    }

    @AfterEach
    fun dropDatabase() {
        seedSource.destroy()
        JdbcTemplate(rootDataSource(null)).execute("drop database if exists $DATABASE")
    }

    @Test
    fun `should create paid payment when membership was paid`() {
        // given
        val period = seedPeriod("2025-09-01", "2026-08-31")
        seedMembership(period, paid = true, price = 45.5, paymentId = "tr_membership")

        // when
        migrate()

        // then
        val row = jdbc.queryForMap("select * from payment where owner_type = 'MEMBERSHIP'")
        assertThat(row["status"]).isEqualTo("PAID")
        assertThat(row["provider_payment_id"]).isEqualTo("tr_membership")
        assertThat(row["amount"]).isEqualTo(45.5)
        assertThat(row["description"]).isEqualTo("Lidgeld 01/09/2025 - 31/08/2026")
        assertThat(row["created_by"]).isEqualTo("seed")
        assertThat(row["version"]).isEqualTo(3)
    }

    @Test
    fun `should create open payment when registration has provider id but is unpaid`() {
        // given
        val activity = seedActivity("Weekend")
        seedActivityRegistration(activity, paid = false, price = 12.0, paymentId = "tr_open")

        // when
        migrate()

        // then
        val statuses = jdbc.queryForList("select status from payment where provider_payment_id = 'tr_open'", String::class.java)
        assertThat(statuses).containsExactly("OPEN")
    }

    @Test
    fun `should skip rows without provider id`() {
        // given
        val activity = seedActivity("Weekend")
        val event = seedEvent("Quiz")
        val period = seedPeriod("2025-09-01", "2026-08-31")
        seedActivityRegistration(activity, paid = true, price = 0.0, paymentId = null)
        seedEventRegistration(event, paid = true, price = 0.0, paymentId = null)
        seedMembership(period, paid = true, price = 0.0, paymentId = null)

        // when
        migrate()

        // then
        assertThat(jdbc.queryForObject("select count(*) from payment", Int::class.java)).isZero()
    }

    @Test
    fun `should copy amount owner id and description when backfilling activity registrations`() {
        // given
        val activity = seedActivity("Weekend")
        val event = seedEvent("Quiz")
        val activityRegistration = seedActivityRegistration(activity, paid = true, price = 12.5, paymentId = "tr_activity")
        val eventRegistration = seedEventRegistration(event, paid = false, price = 7.25, paymentId = "tr_event")

        // when
        migrate()

        // then
        val activityRow = jdbc.queryForMap("select * from payment where owner_type = 'ACTIVITY_REGISTRATION'")
        assertThat(activityRow["owner_id"]).isEqualTo(activityRegistration)
        assertThat(activityRow["amount"]).isEqualTo(12.5)
        assertThat(activityRow["description"]).isEqualTo("Weekend")
        assertThat(activityRow["status"]).isEqualTo("PAID")
        val eventRow = jdbc.queryForMap("select * from payment where owner_type = 'EVENT_REGISTRATION'")
        assertThat(eventRow["owner_id"]).isEqualTo(eventRegistration)
        assertThat(eventRow["amount"]).isEqualTo(7.25)
        assertThat(eventRow["description"]).isEqualTo("Quiz")
        assertThat(eventRow["status"]).isEqualTo("OPEN")
    }

    @Test
    fun `should backfill with fallback description when registration has no activity`() {
        // given
        val registration = seedActivityRegistration(null, paid = false, price = 5.0, paymentId = "tr_no_activity")

        // when
        migrate()

        // then
        val row = jdbc.queryForMap("select * from payment where provider_payment_id = 'tr_no_activity'")
        assertThat(row["owner_id"]).isEqualTo(registration)
        assertThat(row["description"]).isEqualTo("Activiteit")
    }

    @Test
    fun `should backfill with fallback description when membership has no period`() {
        // given
        val membership = seedMembership(null, paid = true, price = 5.0, paymentId = "tr_no_period")

        // when
        migrate()

        // then
        val row = jdbc.queryForMap("select * from payment where provider_payment_id = 'tr_no_period'")
        assertThat(row["owner_id"]).isEqualTo(membership)
        assertThat(row["description"]).isEqualTo("Lidgeld")
    }

    @Test
    fun `should backfill with fallback description when event has no name`() {
        // given
        val event = seedEvent(null)
        val noEvent = seedEventRegistration(null, paid = false, price = 3.0, paymentId = "tr_no_event")
        val unnamed = seedEventRegistration(event, paid = false, price = 3.0, paymentId = "tr_no_name")

        // when
        migrate()

        // then
        val descriptions = jdbc.queryForList("select description from payment where owner_type = 'EVENT_REGISTRATION'", String::class.java)
        assertThat(descriptions).containsExactly("Evenement", "Evenement")
        assertThat(jdbc.queryForObject("select count(*) from payment where owner_id in ($noEvent, $unnamed)", Int::class.java)).isEqualTo(2)
    }

    @Test
    fun `should fail when two registrations share a provider id`() {
        // given
        val activity = seedActivity("Weekend")
        val event = seedEvent("Quiz")
        seedActivityRegistration(activity, paid = true, price = 1.0, paymentId = "tr_duplicate")
        seedEventRegistration(event, paid = true, price = 1.0, paymentId = "tr_duplicate")

        // when
        val result = assertThatThrownBy { migrate() }

        // then
        result.isInstanceOf(FlywayException::class.java)
    }

    private fun migrate() {
        Flyway.configure().dataSource(rootDataSource(DATABASE)).target("2").load().migrate()
    }

    private fun rootDataSource(database: String?) = DriverManagerDataSource(
        "jdbc:mariadb://${container.host}:${container.getMappedPort(3306)}/${database.orEmpty()}",
        "root",
        container.password
    )

    private fun insert(table: String, columns: String, vararg values: Any?): Int {
        val placeholders = values.joinToString(",") { "?" }
        jdbc.update("insert into $table ($columns) values ($placeholders)", *values)
        return jdbc.queryForObject("select last_insert_id()", Int::class.java)!!
    }

    private fun seedPeriod(start: String, end: String) =
        insert("membership_period", "version, start, end, price, reduction_factor, sibling_reduction", 0, start, end, 10.0, 3.0, 0.0)

    private fun seedMembership(period: Int?, paid: Boolean, price: Double, paymentId: String?) = insert(
        "membership",
        "created_by, created_date, last_modified_by, last_modified_date, version, paid, payment_id, price, period_id",
        "seed", "2025-09-02 10:00:00", "editor", "2025-09-03 11:00:00", 3, paid, paymentId, price, period
    )

    private fun seedActivity(name: String) = insert(
        "activity",
        "version, name, price, cancellable, cancelled, send_complete_confirmation, send_confirmation, reduction_factor, sibling_reduction",
        0, name, 0.0, false, false, false, false, 3.0, 0.0
    )

    private fun seedEvent(name: String?) = insert(
        "event",
        "version, name, price, cancellable, cancelled, send_complete_confirmation, send_confirmation, needs_mobile",
        0, name, 0.0, false, false, false, false, false
    )

    private fun seedActivityRegistration(activity: Int?, paid: Boolean, price: Double, paymentId: String?) = insert(
        "activity_registration", "version, paid, payment_id, price, completed, subscribable_id",
        0, paid, paymentId, price, false, activity
    )

    private fun seedEventRegistration(event: Int?, paid: Boolean, price: Double, paymentId: String?) = insert(
        "event_registration", "version, paid, payment_id, price, completed, subscribable_id",
        0, paid, paymentId, price, false, event
    )

    companion object {
        private const val DATABASE = "payment_backfill"
    }
}
