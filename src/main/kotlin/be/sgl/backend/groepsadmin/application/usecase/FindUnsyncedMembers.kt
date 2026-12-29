package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.HasNoActiveMembership
import be.sgl.backend.groepsadmin.web.dto.ExternalMember
import be.sgl.backend.membership.MembershipApi
import be.sgl.backend.people.UserApi

@ExternalUsecase
class FindUnsyncedMembers(
    private val fetchExternalMembersById: FetchExternalMembersById,
    private val fetchUsersWithExternalOpenRegistrations: FetchUsersWithExternalOpenRegistrations,
    private val membershipApi: MembershipApi,
    private val userApi: UserApi,
    private val classifyMember: ClassifyMember
) {

    fun execute(): List<ExternalMember> {
        val externalMembers = fetchExternalMembersById.execute()
        val openRegistrations = fetchUsersWithExternalOpenRegistrations.execute()
        val memberships = membershipApi.findCurrentMemberships()
        val profiles = userApi.findProfiles(memberships.map { it.userId }.toSet())
        val unsyncedMembers = memberships.mapNotNull { membership ->
            val profile = profiles[membership.userId] ?: return@mapNotNull null
            classifyMember.execute(profile, openRegistrations, externalMembers, false)
                ?.let { ExternalMember.fromProfile(profile, it) }
        }
        return unsyncedMembers + externalMembers.values.map { it.apply { syncState = HasNoActiveMembership() } }
    }
}
