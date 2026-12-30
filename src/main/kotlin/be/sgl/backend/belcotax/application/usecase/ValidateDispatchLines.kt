package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.belcotax.application.DispatchSchemas
import be.sgl.backend.belcotax.domain.DispatchLine
import be.sgl.backend.shared.exception.LocalizedException
import be.sgl.backend.shared.util.Usecase
import be.sgl.backend.shared.util.isValidKbo
import be.sgl.backend.shared.util.isValidNis

@Usecase
class ValidateDispatchLines(private val dispatchSchemas: DispatchSchemas) {

    fun execute(lines: List<DispatchLine>) {
        val problems = lines.flatMap { line -> problemsOf(line, lines).map { "${line.label}: $it" } }
        if (problems.isNotEmpty()) {
            throw LocalizedException("belcotax.service.dispatch.invalid", problems.joinToString("\n"))
        }
    }

    private fun problemsOf(line: DispatchLine, lines: List<DispatchLine>): List<String> {
        return dispatchSchemas.validate(line.content).ifEmpty {
            listOfNotNull(identificationProblem(line), sharedKeyProblem(line, lines), ownerAddressProblem(line, lines))
        }
    }

    private fun identificationProblem(line: DispatchLine): String? {
        val identification = line.content["i"] as? Map<*, *> ?: return null
        return when {
            (identification["ssin"] as? String)?.isValidNis() == false -> "ongeldig rijksregisternummer"
            (identification["cbein"] as? String)?.isValidKbo() == false -> "ongeldig ondernemingsnummer"
            else -> null
        }
    }

    private fun sharedKeyProblem(line: DispatchLine, lines: List<DispatchLine>): String? {
        val firstLine = lines.first { it.content["k"] == line.content["k"] }
        return if (firstLine === line) null else "heeft hetzelfde rijksregisternummer als ${firstLine.label}"
    }

    private fun ownerAddressProblem(line: DispatchLine, lines: List<DispatchLine>): String? {
        val isOwner = lines.any { it.content["d"] == line.content["k"] }
        val address = line.content["a"] as? Map<*, *>
        return if (isOwner && address?.keys?.containsAll(REQUIRED_OWNER_ADDRESS) != true) "onvolledig adres" else null
    }

    companion object {
        private val REQUIRED_OWNER_ADDRESS = setOf("s", "p", "c", "l")
    }
}
