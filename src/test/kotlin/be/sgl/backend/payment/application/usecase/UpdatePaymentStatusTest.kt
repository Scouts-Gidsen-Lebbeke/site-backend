package be.sgl.backend.payment.application.usecase

import be.sgl.backend.payment.PaymentCanceled
import be.sgl.backend.payment.PaymentCompleted
import be.sgl.backend.payment.PaymentRefunded
import be.sgl.backend.payment.application.CheckoutProvider
import be.sgl.backend.payment.application.SimplifiedPaymentStatus
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.PaymentTestMother.payment
import be.sgl.backend.payment.domain.repository.PaymentRepository
import be.sgl.backend.shared.util.anyValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.ApplicationEventPublisher

@ExtendWith(MockitoExtension::class)
class UpdatePaymentStatusTest {

    @Mock
    lateinit var paymentRepository: PaymentRepository
    @Mock
    lateinit var checkoutProvider: CheckoutProvider
    @Mock
    lateinit var eventPublisher: ApplicationEventPublisher
    @InjectMocks
    lateinit var testee: UpdatePaymentStatus

    private val providerPaymentId = "tr_1"

    @Test
    fun `should publish completed and mark paid when provider reports paid`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.OPEN).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.PAID)

        // when
        testee.execute(providerPaymentId)

        // then
        assertThat(payment.status).isEqualTo(PaymentStatus.PAID)
        then(paymentRepository).should().save(payment)
        then(eventPublisher).should().publishEvent(PaymentCompleted(payment.ownerType, payment.ownerId))
    }

    @Test
    fun `should publish nothing when paid payment is reported paid again`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.PAID).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.PAID)

        // when
        testee.execute(providerPaymentId)

        // then
        then(paymentRepository).should(never()).save(anyValue())
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should publish canceled when provider reports cancelled`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.OPEN).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.CANCELLED)

        // when
        testee.execute(providerPaymentId)

        // then
        assertThat(payment.status).isEqualTo(PaymentStatus.CANCELED)
        then(paymentRepository).should().save(payment)
        then(eventPublisher).should().publishEvent(PaymentCanceled(payment.ownerType, payment.ownerId))
    }

    @Test
    fun `should publish nothing when canceled payment is reported cancelled again`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.CANCELED).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.CANCELLED)

        // when
        testee.execute(providerPaymentId)

        // then
        then(paymentRepository).should(never()).save(anyValue())
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should throw when paid payment is reported cancelled`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.PAID).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.CANCELLED)

        // when / then
        assertThatThrownBy { testee.execute(providerPaymentId) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("This payment should never have been marked as paid!")
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should publish refunded with amount minus refund cost when provider reports refunded`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).amount(10.0).status(PaymentStatus.REFUNDING).build()
        val refundCost = 1.0
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.REFUNDED)
        given(checkoutProvider.getRefundCost(payment)).willReturn(refundCost)

        // when
        testee.execute(providerPaymentId)

        // then
        assertThat(payment.status).isEqualTo(PaymentStatus.REFUNDED)
        then(paymentRepository).should().save(payment)
        then(eventPublisher).should().publishEvent(PaymentRefunded(payment.ownerType, payment.ownerId, payment.amount - refundCost))
    }

    @Test
    fun `should clamp refunded amount to zero when refund cost exceeds amount`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).amount(0.5).status(PaymentStatus.REFUNDING).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.REFUNDED)
        given(checkoutProvider.getRefundCost(payment)).willReturn(1.0)

        // when
        testee.execute(providerPaymentId)

        // then
        then(eventPublisher).should().publishEvent(PaymentRefunded(payment.ownerType, payment.ownerId, 0.0))
    }

    @Test
    fun `should publish nothing when refunded payment is reported refunded again`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.REFUNDED).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.REFUNDED)

        // when
        testee.execute(providerPaymentId)

        // then
        then(paymentRepository).should(never()).save(anyValue())
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when provider id is unknown`() {
        // given
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(null)

        // when
        testee.execute(providerPaymentId)

        // then
        then(checkoutProvider).shouldHaveNoInteractions()
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should do nothing when payment is ongoing`() {
        // given
        val payment = payment().providerPaymentId(providerPaymentId).status(PaymentStatus.OPEN).build()
        given(paymentRepository.findByProviderPaymentId(providerPaymentId)).willReturn(payment)
        given(checkoutProvider.getPaymentStatusById(providerPaymentId)).willReturn(SimplifiedPaymentStatus.ONGOING)

        // when
        testee.execute(providerPaymentId)

        // then
        assertThat(payment.status).isEqualTo(PaymentStatus.OPEN)
        then(paymentRepository).should(never()).save(anyValue())
        then(eventPublisher).shouldHaveNoInteractions()
    }
}
