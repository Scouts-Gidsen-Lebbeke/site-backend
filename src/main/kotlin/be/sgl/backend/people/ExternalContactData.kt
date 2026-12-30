package be.sgl.backend.people

data class ExternalContactData(
    val externalId: String,
    val firstName: String,
    val name: String,
    val role: ContactRole,
    val addressExternalId: String?,
    val mobile: String?,
    val email: String?
)
