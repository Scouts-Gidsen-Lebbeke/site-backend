package be.sgl.backend.payment.application

import be.sgl.backend.payment.CheckoutRequest
import be.sgl.backend.payment.Customer
import be.sgl.backend.payment.domain.PaymentStatus
import be.sgl.backend.payment.domain.entity.Payment
import be.sgl.backend.payment.domain.entity.PaymentTestMother.payment
import be.sgl.backend.payment.domain.repository.PaymentRepository
import be.sgl.backend.shared.config.MockedCheckoutProvider
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import be.sgl.backend.shared.util.eqValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class PaymentApiImplTest {

    @Mock
    lateinit var paymentRepository: PaymentRepository
    @Mock
    lateinit var checkoutProvider: CheckoutProvider
    @InjectMocks
    lateinit var testee: PaymentApiImpl

    private val ownerType = "ACTIVITY_REGISTRATION"
    private val ownerId = 5
    private val confirmationToken = "3f0c6a52-6f0e-4a55-9a55-0b8f4b0c1d2e"
    private val checkoutUrl = "https://mollie/checkout"
    private val customer = Customer("Jan Peeters", "jan@corp.com", "cst_1")

    private fun checkoutRequest(ownerId: Int = this.ownerId) =
        CheckoutRequest(ownerType, ownerId, 12.5, "Kamp", customer, "activities", 3, confirmationToken)

    private fun givenSaveReturnsArgument() {
        given(paymentRepository.save(anyValue<Payment>())).willAnswer { it.getArgument<Payment>(0) }
    }

    @Nested
    inner class StartCheckout {

        @Test
        fun `should save open payment with provider id when starting checkout`() {
            // given
            val request = checkoutRequest()
            val providerPaymentId = "tr_1"
            val captor = argumentCaptor<Payment>()
            givenSaveReturnsArgument()
            given(checkoutProvider.createCheckoutUrl(eqValue(customer), anyValue(), eqValue(request.domain), eqValue(request.payableId), eqValue(confirmationToken)))
                .willAnswer {
                    it.getArgument<Payment>(1).providerPaymentId = providerPaymentId
                    checkoutUrl
                }

            // when
            val result = testee.startCheckout(request)

            // then
            assertThat(result).isEqualTo(checkoutUrl)
            then(paymentRepository).should(times(2)).save(captureValue(captor))
            val saved = captor.value
            assertThat(saved.ownerType).isEqualTo(request.ownerType)
            assertThat(saved.ownerId).isEqualTo(request.ownerId)
            assertThat(saved.amount).isEqualTo(request.amount)
            assertThat(saved.description).isEqualTo(request.description)
            assertThat(saved.status).isEqualTo(PaymentStatus.OPEN)
            assertThat(saved.providerPaymentId).isEqualTo(providerPaymentId)
        }

        @Test
        fun `should throw when owner already has a payment`() {
            // given
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(payment().build())

            // when / then
            assertThatThrownBy { testee.startCheckout(checkoutRequest()) }
                .isInstanceOf(IllegalStateException::class.java)
            then(paymentRepository).should(never()).save(anyValue())
            then(checkoutProvider).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class WithMockedCheckoutProvider {

        private val testee by lazy { PaymentApiImpl(paymentRepository, MockedCheckoutProvider()) }

        @Test
        fun `should give different provider ids when starting two checkouts`() {
            // given
            val captor = argumentCaptor<Payment>()
            givenSaveReturnsArgument()

            // when
            testee.startCheckout(checkoutRequest(1))
            testee.startCheckout(checkoutRequest(2))

            // then
            then(paymentRepository).should(times(4)).save(captureValue(captor))
            val providerIds = captor.allValues.map { it.providerPaymentId }.distinct()
            assertThat(providerIds).hasSize(2).doesNotContainNull()
        }
    }

    @Nested
    inner class CheckoutUrlOf {

        @Test
        fun `should return the provider checkout url when owner has a payment`() {
            // given
            val payment = payment().ownerType(ownerType).ownerId(ownerId).build()
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(payment)
            given(checkoutProvider.getCheckoutUrl(payment)).willReturn(checkoutUrl)

            // when
            val result = testee.checkoutUrlOf(ownerType, ownerId)

            // then
            assertThat(result).isEqualTo(checkoutUrl)
        }

        @Test
        fun `should throw when owner has no payment on checkout url`() {
            // given
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(null)

            // when / then
            assertThatThrownBy { testee.checkoutUrlOf(ownerType, ownerId) }
                .isInstanceOf(IllegalStateException::class.java)
            then(checkoutProvider).shouldHaveNoInteractions()
        }
    }

    @Test
    fun `should delegate the confirmation url to the provider when asked for one`() {
        // given
        val confirmationUrl = "https://site/activities/confirmation.html"
        given(checkoutProvider.createRedirectUrl("activities", 3, confirmationToken)).willReturn(confirmationUrl)

        // when
        val result = testee.confirmationUrl("activities", 3, confirmationToken)

        // then
        assertThat(result).isEqualTo(confirmationUrl)
    }

    @Nested
    inner class Refund {

        @Test
        fun `should mark refunding when provider refunds`() {
            // given
            val payment = payment().ownerType(ownerType).ownerId(ownerId).status(PaymentStatus.PAID).build()
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(payment)
            given(checkoutProvider.refundPayment(payment)).willReturn(true)

            // when
            val result = testee.refund(ownerType, ownerId)

            // then
            assertThat(result).isTrue()
            assertThat(payment.status).isEqualTo(PaymentStatus.REFUNDING)
            then(paymentRepository).should().save(payment)
        }

        @Test
        fun `should keep paid status when provider refuses refund`() {
            // given
            val payment = payment().ownerType(ownerType).ownerId(ownerId).status(PaymentStatus.PAID).build()
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(payment)
            given(checkoutProvider.refundPayment(payment)).willReturn(false)

            // when
            val result = testee.refund(ownerType, ownerId)

            // then
            assertThat(result).isFalse()
            assertThat(payment.status).isEqualTo(PaymentStatus.PAID)
            then(paymentRepository).should(never()).save(anyValue())
        }

        @Test
        fun `should return false when owner has no payment on refund`() {
            // given
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(null)

            // when
            val result = testee.refund(ownerType, ownerId)

            // then
            assertThat(result).isFalse()
            then(checkoutProvider).shouldHaveNoInteractions()
        }

        @Test
        fun `should throw when refunding unpaid payment`() {
            // given
            val payment = payment().ownerType(ownerType).ownerId(ownerId).status(PaymentStatus.OPEN).build()
            given(paymentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)).willReturn(payment)

            // when / then
            assertThatThrownBy { testee.refund(ownerType, ownerId) }
                .isInstanceOf(IllegalStateException::class.java)
            then(checkoutProvider).shouldHaveNoInteractions()
        }
    }
}
