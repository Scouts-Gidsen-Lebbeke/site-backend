package be.sgl.backend.access.application.usecase

import be.sgl.backend.access.AccessApi
import be.sgl.backend.organization.RoleApi
import be.sgl.backend.people.CheckForInitialRun
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.config.CustomUserDetails
import be.sgl.backend.shared.util.ForInternalOrganization
import jakarta.annotation.PostConstruct
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
@ForInternalOrganization
class CheckForInitialRunInternal(
    private val userApi: UserApi,
    private val roleApi: RoleApi,
    private val accessApi: AccessApi
) : CheckForInitialRun {

    private var isInitialRun = false

    @PostConstruct
    fun checkInitialRun() {
        isInitialRun = userApi.countUsers() == 0L
    }

    @Transactional
    override fun execute(userDetails: CustomUserDetails): Int? {
        if (!isInitialRun) return null
        val adminRole = roleApi.ensureAdminRole(null, null)
        val userId = userApi.createFromLogin(userDetails)
        adminRole?.let { accessApi.assign(userId, it.id) }
        isInitialRun = false
        return userId
    }
}
