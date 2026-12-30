package be.sgl.backend.belcotax.web

import be.sgl.backend.belcotax.application.BelcotaxSigningKey
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.BeanDefinitionRegistry
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.security.KeyPairGenerator
import java.util.Base64

class BelcotaxKeyControllerTest {

    private val configuredKey = Base64.getEncoder()
        .encodeToString(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private.encoded)
    private val contextRunner = ApplicationContextRunner().withInitializer { context ->
        AnnotatedBeanDefinitionReader(context as BeanDefinitionRegistry, context.environment)
            .register(BelcotaxSigningKey::class.java, BelcotaxKeyController::class.java)
    }

    @Test
    fun `should return the public key set as json when requested`() {
        // given
        val mockMvc = MockMvcBuilders.standaloneSetup(BelcotaxKeyController(BelcotaxSigningKey(configuredKey))).build()

        // when
        val result = mockMvc.perform(get("/belcotax/oauth/jwks"))

        // then
        result.andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
            .andExpect(jsonPath("$.keys[0].kid").isNotEmpty)
            .andExpect(jsonPath("$.keys[0].d").doesNotExist())
    }

    @Test
    fun `should be available when a private key is configured`() {
        // given
        val configured = contextRunner.withPropertyValues("belcotax.api.private-key=$configuredKey")

        // when / then
        configured.run { assertThat(it.getBeansOfType(BelcotaxKeyController::class.java)).hasSize(1) }
    }

    @Test
    fun `should not be available when no private key is configured`() {
        // given
        val unconfigured = contextRunner.withPropertyValues("belcotax.api.private-key=")

        // when / then
        unconfigured.run { assertThat(it.getBeansOfType(BelcotaxKeyController::class.java)).isEmpty() }
    }
}
