package be.sgl.backend.payment.domain.repository

import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.payment.domain.entity.PaymentTestMother.payment
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.random.Random

@IntegrationTest
class PaymentRepositoryTest {

    @Autowired
    private lateinit var testee: PaymentRepository

    private val created = mutableListOf<Payment>()
    private val ownerId = Random.nextInt(1_000_000, 2_000_000)
    private val suffix = UUID.randomUUID().toString()

    @AfterEach
    fun cleanUp() {
        testee.deleteAll(created)
    }

    private fun save(payment: Payment) = testee.save(payment).also { created.add(it) }

    @Test
    fun `should find payment by provider id`() {
        // given
        val saved = save(payment().ownerId(ownerId).providerPaymentId("tr_find_$suffix").build())
        save(payment().ownerId(ownerId + 1).providerPaymentId("tr_other_$suffix").build())

        // when
        val result = testee.findByProviderPaymentId("tr_find_$suffix")

        // then
        assertThat(result?.id).isEqualTo(saved.id)
    }

    @Test
    fun `should find payment by owner`() {
        // given
        val saved = save(payment().ownerType("MEMBERSHIP").ownerId(ownerId).providerPaymentId("tr_owner_$suffix").build())
        save(payment().ownerType("ACTIVITY_REGISTRATION").ownerId(ownerId).providerPaymentId("tr_same_id_$suffix").build())

        // when
        val result = testee.findByOwnerTypeAndOwnerId("MEMBERSHIP", ownerId)

        // then
        assertThat(result?.id).isEqualTo(saved.id)
        assertThat(result?.status).isEqualTo(PaymentStatus.OPEN)
    }
}
