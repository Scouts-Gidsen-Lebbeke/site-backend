package be.sgl.backend.payment.domain

import be.sgl.backend.payment.domain.PaymentTestMother.payment
import be.sgl.backend.shared.util.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class PaymentRepositoryTest {

    @Autowired
    private lateinit var testee: PaymentRepository

    @AfterEach
    fun cleanUp() {
        testee.deleteAll()
    }

    @Test
    fun `should find payment by provider id`() {
        // given
        val saved = testee.save(payment().providerPaymentId("tr_find").build())
        testee.save(payment().ownerId(2).providerPaymentId("tr_other").build())

        // when
        val result = testee.findByProviderPaymentId("tr_find")

        // then
        assertThat(result?.id).isEqualTo(saved.id)
    }

    @Test
    fun `should find payment by owner`() {
        // given
        val saved = testee.save(payment().ownerType("MEMBERSHIP").ownerId(7).providerPaymentId("tr_owner").build())
        testee.save(payment().ownerType("ACTIVITY_REGISTRATION").ownerId(7).providerPaymentId("tr_same_id").build())

        // when
        val result = testee.findByOwnerTypeAndOwnerId("MEMBERSHIP", 7)

        // then
        assertThat(result?.id).isEqualTo(saved.id)
        assertThat(result?.status).isEqualTo(PaymentStatus.OPEN)
    }
}
