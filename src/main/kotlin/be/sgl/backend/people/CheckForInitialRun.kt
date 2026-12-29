package be.sgl.backend.people

import be.sgl.backend.shared.config.CustomUserDetails

fun interface CheckForInitialRun {
    fun execute(userDetails: CustomUserDetails): Int?
}
