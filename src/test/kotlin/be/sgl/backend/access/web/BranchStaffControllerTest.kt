package be.sgl.backend.access.web

import be.sgl.backend.access.domain.entity.UserRoleTestMother.userRole
import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.organization.domain.entity.Branch
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.entity.RoleTestMother.staffRole
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.StaffDataTestMother.staffData
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.setting.SettingId
import be.sgl.backend.setting.domain.entity.SettingTestMother.setting
import be.sgl.backend.setting.domain.repository.SettingRepository
import be.sgl.backend.shared.util.IntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class BranchStaffControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var settingRepository: SettingRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository

    @AfterEach
    fun cleanUp() {
        userRoleRepository.deleteAll()
        userRepository.deleteAll()
        roleRepository.deleteAll()
        branchRepository.deleteAll()
        settingRepository.deleteAll()
    }

    private fun persistedBranchWithStaff(nickname: String): Branch {
        val branch = branchRepository.save(branch().id(null).name("Welpen").build())
        val role = roleRepository.save(staffRole(branch).id(null).build())
        val staff = userRepository.save(user().id(null).username("staff").firstName("Jan").staffData(staffData().totem("Bever").nickname(branch.id!!, nickname).build()).build())
        userRoleRepository.save(userRole().userId(staff.id!!).roleId(role.id!!).build())
        return branch
    }

    @Test
    fun `should list staff with branch nickname when staff is visible`() {
        // given
        val nickname = "Akela"
        val branch = persistedBranchWithStaff(nickname)

        // when
        val result = mockMvc.perform(get("/branches/${branch.id}/staff"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].firstName").value("Jan"))
            .andExpect(jsonPath("$[0].nickname").value(nickname))
            .andExpect(jsonPath("$[0].totem").value("Bever"))
    }

    @Test
    fun `should return empty list when STAFF_VISIBLE is false`() {
        // given
        val branch = persistedBranchWithStaff("Akela")
        settingRepository.save(setting().id(SettingId.STAFF_VISIBLE).value(false).build())

        // when
        val result = mockMvc.perform(get("/branches/${branch.id}/staff"))

        // then
        result.andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(0))
    }

    @Test
    fun `should return 404 when branch id is unknown`() {
        // given
        val unknownId = Int.MAX_VALUE

        // when
        val result = mockMvc.perform(get("/branches/$unknownId/staff"))

        // then
        result.andExpect(status().isNotFound)
    }
}
