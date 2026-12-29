package be.sgl.backend

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.core.ApplicationModules
import org.springframework.modulith.docs.Documenter

class ModularityTest {

    private val modules = ApplicationModules.of(SiteBackendApplication::class.java)

    @Test
    fun `should report no violations when verifying all modules`() {
        // given

        // when / then
        assertThatCode { modules.verify() }.doesNotThrowAnyException()
    }

    @Test
    fun `should have a module declaration when a package is an application module`() {
        // given
        val names = modules.map { it.identifier.toString() }

        // when
        val undeclared = names.filterNot(::hasModuleDeclaration)

        // then
        assertThat(names).isNotEmpty()
        assertThat(undeclared).isEmpty()
    }

    @Test
    fun `should write the module documentation when the modules are valid`() {
        // given
        val testee = Documenter(modules, Documenter.Options.defaults().withOutputFolder(DOCUMENTATION_FOLDER))

        // when / then
        assertThatCode { testee.writeDocumentation() }.doesNotThrowAnyException()
    }

    private fun hasModuleDeclaration(name: String): Boolean {
        val declaration = "${javaClass.packageName}.$name.${name.replaceFirstChar(Char::uppercase)}Module"
        return runCatching { Class.forName(declaration) }.getOrNull()?.isAnnotationPresent(ApplicationModule::class.java) ?: false
    }

    companion object {
        private const val DOCUMENTATION_FOLDER = "docs/modules"
    }
}
