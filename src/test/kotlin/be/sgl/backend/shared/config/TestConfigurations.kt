package be.sgl.backend.shared.config

import be.sgl.backend.payment.application.CheckoutProvider
import org.mockito.Mockito.mock
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.mail.javamail.JavaMailSender

@TestConfiguration
class TestConfigurations {
    @Bean
    @Primary
    fun checkoutProvider(): CheckoutProvider {
        return MockedCheckoutProvider()
    }
}