package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.DispatchSchemas
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase

@Usecase
class ValidateDispatchLines(private val dispatchSchemas: DispatchSchemas) {

    fun execute(lines: List<DispatchLine>) {
        val problems = lines.flatMap { line -> problemsOf(line).map { "${line.label}: $it" } }
        if (problems.isNotEmpty()) {
            throw LocalizedException("belcotax.service.dispatch.invalid", problems.joinToString("\n"))
        }
    }

    private fun problemsOf(line: DispatchLine): List<String> {
        val sharedNationalNumber = SHARED_NATIONAL_NUMBER.takeIf { line.content["b"] != null && line.content["b"] == line.content["childRef"] }
        return dispatchSchemas.validate(line.content) + listOfNotNull(sharedNationalNumber)
    }

    companion object {
        private const val SHARED_NATIONAL_NUMBER = "ouder en kind hebben hetzelfde rijksregisternummer"
    }
}
