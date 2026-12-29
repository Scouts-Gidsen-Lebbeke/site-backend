package be.sgl.backend.people

data class ExternalUserUpdate(
    val mobile: String?,
    val accountNo: String?,
    val memberId: String?,
    val addresses: List<ExternalAddress>,
    val contacts: List<ExternalContactData>
)
