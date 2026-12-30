package be.sgl.backend.groepsadmin.web.dto

import be.sgl.backend.groepsadmin.application.SyncState
import be.sgl.backend.people.UserProfile

data class ExternalMember(
    val userId: Int?,
    val firstName: String?,
    val name: String?,
    val email: String?,
    val externalId: String?,
    var syncState: SyncState?
) {
    companion object {
        fun fromProfile(profile: UserProfile, syncState: SyncState): ExternalMember {
            return ExternalMember(profile.id, profile.firstName, profile.name, profile.email, profile.externalId, syncState)
        }

        fun fromExternal(firstName: String?, lastName: String?, email: String?, externalId: String?): ExternalMember {
            return ExternalMember(null, firstName, lastName, email, externalId, null)
        }
    }
}
