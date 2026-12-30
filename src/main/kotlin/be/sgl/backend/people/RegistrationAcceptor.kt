package be.sgl.backend.people

fun interface RegistrationAcceptor {
    fun accept(profile: UserProfile)
}
