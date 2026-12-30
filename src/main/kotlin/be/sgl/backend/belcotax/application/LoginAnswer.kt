package be.sgl.backend.belcotax.application

class LoginAnswer(private val code: String?, val issuer: String? = null, val error: String? = null) {
    val usableCode get() = code.takeIf { error == null }
}
