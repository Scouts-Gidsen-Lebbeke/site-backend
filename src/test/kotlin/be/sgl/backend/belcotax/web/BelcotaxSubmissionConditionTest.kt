package be.sgl.backend.belcotax.web

import be.sgl.backend.belcotax.application.BelcotaxApiConfig
import be.sgl.backend.belcotax.application.BelcotaxLoginClient
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.BeanDefinitionRegistry
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader
import tools.jackson.databind.json.JsonMapper

class BelcotaxSubmissionConditionTest {

    private val contextRunner = ApplicationContextRunner()
        .withBean(JsonMapper::class.java, { JsonMapper() })
        .withPropertyValues(
            "belcotax.api.environment=",
            "belcotax.api.auth-url=",
            "belcotax.api.api-url=",
            "belcotax.api.redirect-uri=https://site.be/callback",
            "belcotax.api.return-url=https://site.be"
        )
        .withInitializer { context ->
            AnnotatedBeanDefinitionReader(context as BeanDefinitionRegistry, context.environment)
                .register(BelcotaxApiConfig::class.java, BelcotaxLoginClient::class.java, BelcotaxSubmissionController::class.java)
        }

    @Test
    fun `should not have submission endpoints when no client id is configured`() {
        // given
        val unconfigured = contextRunner.withPropertyValues("belcotax.api.client-id=")

        // when / then
        unconfigured.run {
            assertThat(it).hasNotFailed()
            assertThat(it.getBeansOfType(BelcotaxSubmissionController::class.java)).isEmpty()
        }
    }

    @Test
    fun `should fail to start when the client id has no private key`() {
        // given
        val withoutKey = contextRunner.withPropertyValues("belcotax.api.client-id=clientId")

        // when / then
        withoutKey.run { assertThat(it).hasFailed() }
    }
}
