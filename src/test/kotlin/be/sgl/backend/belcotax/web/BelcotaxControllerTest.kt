package be.sgl.backend.belcotax.web

import be.sgl.backend.access.domain.repository.UserRoleRepository
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.entity.RegistrationTestMother.activityRegistration
import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.domain.repository.ActivityRestrictionRepository
import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.entity.BranchTestMother.branch
import be.sgl.backend.organization.domain.entity.Organization
import be.sgl.backend.organization.domain.entity.OrganizationTestMother.organization
import be.sgl.backend.organization.domain.repository.BranchRepository
import be.sgl.backend.organization.domain.repository.OrganizationRepository
import be.sgl.backend.organization.domain.repository.RoleRepository
import be.sgl.backend.people.domain.entity.ContactTestMother.contact
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.setting.SettingId
import be.sgl.backend.setting.domain.entity.SettingTestMother.setting
import be.sgl.backend.setting.domain.repository.SettingRepository
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.image.ImageService.Companion.IMAGE_BASE_PATH
import be.sgl.backend.shared.image.ImageService.ImageDirectory.ORGANIZATION
import be.sgl.backend.shared.util.IntegrationTest
import be.sgl.backend.shared.util.PersistedUsers
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders.CONTENT_DISPOSITION
import org.springframework.http.MediaType.APPLICATION_NDJSON
import org.springframework.http.MediaType.APPLICATION_PDF
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.json.JsonMapper
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.util.UUID
import javax.imageio.ImageIO

@IntegrationTest
class BelcotaxControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc
    @Autowired
    private lateinit var userRepository: UserRepository
    @Autowired
    private lateinit var contactRepository: ContactRepository
    @Autowired
    private lateinit var roleRepository: RoleRepository
    @Autowired
    private lateinit var userRoleRepository: UserRoleRepository
    @Autowired
    private lateinit var branchRepository: BranchRepository
    @Autowired
    private lateinit var activityRepository: ActivityRepository
    @Autowired
    private lateinit var restrictionRepository: ActivityRestrictionRepository
    @Autowired
    private lateinit var registrationRepository: ActivityRegistrationRepository
    @Autowired
    private lateinit var addressRepository: AddressRepository
    @Autowired
    private lateinit var organizationRepository: OrganizationRepository
    @Autowired
    private lateinit var settingRepository: SettingRepository

    private val users by lazy { PersistedUsers(userRepository, roleRepository, userRoleRepository) }
    private val cleanUps = mutableListOf<() -> Unit>()
    private val fiscalYear = LocalDate.now().year - 1

    @AfterEach
    fun cleanUp() {
        cleanUps.reversed().forEach { it() }
        cleanUps.clear()
        users.deleteAll()
    }

    private fun persistOrganization(organization: Organization) {
        if (organizationRepository.getByType(organization.type) != null) return
        organization.address = addressRepository.save(organization.address)
        val saved = organizationRepository.save(organization)
        cleanUps += {
            organizationRepository.deleteById(saved.id!!)
            addressRepository.delete(saved.address)
        }
    }

    private fun persistSetting(id: SettingId, value: String) {
        settingRepository.save(setting().id(id).value(value).build())
        cleanUps += { settingRepository.deleteById(id.name) }
    }

    private fun persistSignature(): String {
        val signature = Files.createDirectories(Path.of(IMAGE_BASE_PATH, ORGANIZATION.path)).resolve("${UUID.randomUUID()}.png")
        ImageIO.write(BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", signature.toFile())
        cleanUps += { Files.delete(signature) }
        return signature.fileName.toString()
    }

    private fun persistConfiguration() {
        persistOrganization(organization().id(null).owner().email("info@scouts.be").build())
        persistOrganization(organization().id(null).type(OrganizationType.CERTIFIER).build())
        userRepository.save(user().id(null).username(REPRESENTATIVE).build())
        persistSetting(SettingId.REPRESENTATIVE_USERNAME, REPRESENTATIVE)
        persistSetting(SettingId.REPRESENTATIVE_SIGNATURE, persistSignature())
    }

    private fun persistChildWithPaidActivity(year: Int = fiscalYear) {
        val child = userRepository.save(user().id(null).username(CHILD).name(CHILD_NAME).nis("15031512383")
            .birthdate(LocalDate.of(year - 8, 3, 15)).addresses(address().postalAddress().build()).build())
        val parent = contactRepository.save(contact().id(null).user(child).name(PARENT_NAME).nis("85031512369").build())
        cleanUps += { contactRepository.deleteById(parent.id!!) }
        val branch = branchRepository.save(branch().id(null).build())
        cleanUps += { branchRepository.delete(branch) }
        val activity = activityRepository.save(activity().id(null).build())
        cleanUps += { activityRepository.deleteById(activity.id!!) }
        val restriction = restrictionRepository.save(activityRestriction().id(null).activity(activity).branchId(branch.id!!).build())
        cleanUps += { restrictionRepository.deleteById(restriction.id!!) }
        val start = LocalDate.of(year, 7, 1).atTime(10, 0)
        val registration = registrationRepository.save(activityRegistration().id(null).activity(activity).restriction(restriction)
            .userId(child.id!!).paid().price(100.0).start(start).end(start.plusDays(9)).build())
        cleanUps += { registrationRepository.deleteById(registration.id!!) }
    }

    private fun authenticatedAs(username: String) = userDetails().username(username).build().let {
        authentication(UsernamePasswordAuthenticationToken(it, null, it.authorities))
    }

    private fun getAs(username: String, path: String) = mockMvc.perform(get(path).with(authenticatedAs(username)))

    @Test
    fun `should return the dispatch as json lines when an admin requests it`() {
        // given
        users.admin(ADMIN)
        persistConfiguration()
        persistChildWithPaidActivity(SUPPORTED_YEAR)

        // when
        val result = getAs(ADMIN, "/belcotax/dispatch?year=$SUPPORTED_YEAR")

        // then
        val body = result.andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_NDJSON))
            .andExpect(header().string(CONTENT_DISPOSITION, "attachment; filename=\"belcotax-281.86-$SUPPORTED_YEAR.jsonl\""))
            .andReturn().response.contentAsByteArray.toString(Charsets.UTF_8)
        assertThat(body).contains("\"ln\":[\"$PARENT_NAME\"]", "\"ln\":[\"$CHILD_NAME\"]")
        assertThat(body.trim().lines()).allSatisfy({ line -> assertThat(JsonMapper().readTree(line).has("\$s")).isTrue() })
    }

    @Test
    fun `should return bad request when the year of the dispatch is not supported`() {
        // given
        users.admin(ADMIN)

        // when
        val result = getAs(ADMIN, "/belcotax/dispatch?year=2025")

        // then
        result.andExpect(status().isBadRequest).andExpect(content().string(containsString("inkomstenjaar 2025")))
    }

    @Test
    fun `should forbid the dispatch when the user is not an admin`() {
        // given
        users.withoutRoles(CHILD)

        // when
        val result = getAs(CHILD, "/belcotax/dispatch")

        // then
        result.andExpect(status().isForbidden)
    }

    @Test
    fun `should forbid mailing the forms when the user is not an admin`() {
        // given
        users.withoutRoles(CHILD)

        // when
        val result = getAs(CHILD, "/belcotax/mail")

        // then
        result.andExpect(status().isForbidden)
    }

    @Test
    fun `should return a single pdf when the user has one form`() {
        // given
        persistConfiguration()
        persistChildWithPaidActivity()

        // when
        val result = getAs(CHILD, "/belcotax/form")

        // then
        result.andExpect(status().isOk).andExpect(content().contentType(APPLICATION_PDF))
    }

    @Test
    fun `should return not found when the user of the forms does not exist`() {
        // given

        // when
        val result = getAs(CHILD, "/belcotax/form")

        // then
        result.andExpect(status().isNotFound)
    }

    companion object {
        private const val SUPPORTED_YEAR = 2026
        private const val ADMIN = "admin"
        private const val CHILD = "child"
        private const val REPRESENTATIVE = "representative"
        private const val CHILD_NAME = "Janssens"
        private const val PARENT_NAME = "Peeters"
    }
}
