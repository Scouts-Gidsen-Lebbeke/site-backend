package be.sgl.backend.people.application

import java.time.LocalDateTime
import be.sgl.backend.people.ContactSummary
import be.sgl.backend.people.ExternalAddress
import be.sgl.backend.people.ExternalUserDataTestMother.externalUserData
import be.sgl.backend.people.ExternalUserUpdateTestMother.externalUserUpdate
import be.sgl.backend.people.MedicalStatus
import be.sgl.backend.people.NewUserRegistration
import be.sgl.backend.people.RegistrationAcceptor
import be.sgl.backend.people.StaffMember
import be.sgl.backend.people.UserDTO
import be.sgl.backend.people.UserDeleting
import be.sgl.backend.people.UserProfile
import be.sgl.backend.people.UserSummary
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.people.application.usecase.ApplyExternalUserData
import be.sgl.backend.people.application.usecase.CreateUserFromExternalData
import be.sgl.backend.people.domain.entity.ContactTestMother.contact
import be.sgl.backend.people.domain.entity.MedicalRecordTestMother.medicalRecord
import be.sgl.backend.people.domain.entity.SiblingRelation
import be.sgl.backend.people.domain.entity.StaffDataTestMother.staffData
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.MedicalRecordRepository
import be.sgl.backend.people.domain.repository.SiblingRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.address.AddressDTO
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.config.CustomUserDetailsTestMother.userDetails
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.security.RoleLevel
import be.sgl.backend.shared.security.UserLevelProvider
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argThatValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.mockito.BDDMockito.never
import java.time.LocalDate
import java.util.Optional
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mockito.inOrder
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.context.ApplicationEventPublisher

@ExtendWith(MockitoExtension::class)
class UserApiImplTest {

    @Mock
    lateinit var userRepository: UserRepository
    @Mock
    lateinit var siblingRepository: SiblingRepository
    @Mock
    lateinit var medicalRecordRepository: MedicalRecordRepository
    @Mock
    lateinit var contactRepository: ContactRepository
    @Mock
    lateinit var registrationAcceptor: RegistrationAcceptor
    @Mock
    lateinit var applyExternalUserData: ApplyExternalUserData
    @Mock
    lateinit var createUserFromExternalData: CreateUserFromExternalData
    @Mock
    lateinit var eventPublisher: ApplicationEventPublisher
    @Mock
    lateinit var userLevelProvider: UserLevelProvider
    @InjectMocks
    lateinit var testee: UserApiImpl

    private val branchId = 4

    @Test
    fun `should return id when username exists`() {
        // given
        val user = user().id(7).username(USERNAME).build()
        given(userRepository.findByUsername(USERNAME)).willReturn(user)

        // when
        val result = testee.findIdByUsername(USERNAME)

        // then
        assertThat(result).isEqualTo(user.id)
    }

    @Test
    fun `should return null when username is unknown`() {
        // given
        given(userRepository.findByUsername(USERNAME)).willReturn(null)

        // when
        val result = testee.findIdByUsername(USERNAME)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return the number of users when counting users`() {
        // given
        given(userRepository.count()).willReturn(3L)

        // when
        val result = testee.countUsers()

        // then
        assertThat(result).isEqualTo(3L)
    }

    @Test
    fun `should map staff with branch nickname when finding staff`() {
        // given
        val nickname = "Akela"
        val staffData = staffData().totem("Bever").nickname(branchId, nickname).nickname(branchId + 1, "Other").build()
        val staff = user().id(1).name("Doe").firstName("John").image("john.png").staffData(staffData).build()
        given(userRepository.findAllById(listOf(1))).willReturn(listOf(staff))

        // when
        val result = testee.findStaff(listOf(1), branchId)

        // then
        assertThat(result).containsExactly(StaffMember(staff.name, staff.firstName, staff.image, nickname, staffData.totem))
        then(userRepository).should().findAllById(listOf(1))
        then(userRepository).shouldHaveNoMoreInteractions()
    }

    @Test
    fun `should skip users without staff data when finding staff`() {
        // given
        val staff = user().id(1).build()
        val withoutStaffData = user().id(2).withoutStaffData().build()
        given(userRepository.findAllById(listOf(1, 2))).willReturn(listOf(staff, withoutStaffData))

        // when
        val result = testee.findStaff(listOf(1, 2), branchId)

        // then
        assertThat(result).extracting("firstName").containsExactly(staff.firstName)
    }

    @Test
    fun `should map summary with full name and home address`() {
        // given
        val home = address().street("Kerkstraat").postalAddress().build()
        val user = user().id(3).username(USERNAME).name("Doe").firstName("John").sex(Sex.MALE)
            .birthdate(LocalDate.of(2015, 6, 1)).ageDeviation(1).hasReduction().hasHandicap().nis("15060112383").customerId("cust")
            .addresses(address().build(), home).build()
        given(userRepository.findById(3)).willReturn(Optional.of(user))

        // when
        val result = testee.findSummary(3)

        // then
        assertThat(result).isEqualTo(
            UserSummary(3, USERNAME, "Doe", "John", user.email, LocalDate.of(2015, 6, 1), Sex.MALE, 1, true, true, "15060112383", home, "cust")
        )
        assertThat(result!!.fullName).isEqualTo("John Doe")
    }

    @Test
    fun `should return null summary when user is unknown`() {
        // given
        given(userRepository.findById(99)).willReturn(Optional.empty())

        // when
        val result = testee.findSummary(99)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should find summary by username when username exists`() {
        // given
        given(userRepository.findByUsername(USERNAME)).willReturn(user().id(7).username(USERNAME).build())

        // when
        val result = testee.findSummaryByUsername(USERNAME)

        // then
        assertThat(result).isEqualTo(userSummary().id(7).username(USERNAME).build())
    }

    @Test
    fun `should return null summary when username is unknown`() {
        // given
        given(userRepository.findByUsername(USERNAME)).willReturn(null)

        // when
        val result = testee.findSummaryByUsername(USERNAME)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should map the contacts with a nis when the user exists`() {
        // given
        val user = user().id(1).build()
        val contact = contact().user(user).nis("85031512369").build()
        given(userRepository.findById(1)).willReturn(Optional.of(user))
        given(contactRepository.findContactsByUserAndNisNotNull(user)).willReturn(listOf(contact))

        // when
        val result = testee.findContactsWithNis(1)

        // then
        assertThat(result).containsExactly(ContactSummary(contact.name, contact.firstName, contact.nis))
    }

    @Test
    fun `should return no contacts with a nis when user is unknown`() {
        // given
        given(userRepository.findById(1)).willReturn(Optional.empty())

        // when
        val result = testee.findContactsWithNis(1)

        // then
        assertThat(result).isEmpty()
        then(contactRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should key summaries by id when finding several`() {
        // given
        given(userRepository.findAllById(listOf(1, 2))).willReturn(listOf(user().id(1).build(), user().id(2).build()))

        // when
        val result = testee.findSummaries(listOf(1, 2))

        // then
        assertThat(result).containsOnlyKeys(1, 2)
    }

    @Test
    fun `should fill the level from the level provider when user dtos are requested`() {
        // given
        val user = user().id(1).username(USERNAME).build()
        given(userRepository.findAllById(listOf(1))).willReturn(listOf(user))
        given(userLevelProvider.levelsOf(listOf(1))).willReturn(mapOf(1 to RoleLevel.STAFF))

        // when
        val result = testee.findUserDtos(listOf(1))

        // then
        assertThat(result).containsExactlyEntriesOf(mapOf(1 to UserDTO.of(user, RoleLevel.STAFF)))
    }

    @Test
    fun `should use guest level when the level provider has no level for a user`() {
        // given
        val user = user().id(1).username(USERNAME).build()
        given(userRepository.findAllById(listOf(1))).willReturn(listOf(user))
        given(userLevelProvider.levelsOf(listOf(1))).willReturn(emptyMap())

        // when
        val result = testee.findUserDtos(listOf(1))

        // then
        assertThat(result[1]!!.level).isEqualTo(RoleLevel.GUEST)
    }

    @Test
    fun `should find summary by name and birthdate`() {
        // given
        val birthdate = LocalDate.of(2015, 6, 1)
        given(userRepository.findByNameAndFirstNameAndBirthdate("Doe", "John", birthdate))
            .willReturn(user().id(3).name("Doe").firstName("John").birthdate(birthdate).build())
        given(userRepository.findByNameAndFirstNameAndBirthdate("Roe", "Jane", birthdate)).willReturn(null)

        // when
        val found = testee.findByNameAndBirthdate("Doe", "John", birthdate)
        val missing = testee.findByNameAndBirthdate("Roe", "Jane", birthdate)

        // then
        assertThat(found!!.id).isEqualTo(3)
        assertThat(missing).isNull()
    }

    @Test
    fun `should compute plain age on date when calling ageOn`() {
        // given
        val summary = userSummary().birthdate(LocalDate.of(2015, 6, 1)).ageDeviation(2).build()

        // when
        val before = summary.ageOn(LocalDate.of(2025, 5, 31))
        val on = summary.ageOn(LocalDate.of(2025, 6, 1))

        // then
        assertThat(before).isEqualTo(9)
        assertThat(on).isEqualTo(10)
    }

    @Test
    fun `should register user with address from registration`() {
        // given
        val registration = NewUserRegistration(
            "Doe", "John", "j@d.be", LocalDate.of(2015, 6, 1), "0471234567", Sex.MALE, true,
            AddressDTO(null, "Kerkstraat", "12", null, "9280", "Lebbeke", "BE", null, true)
        )
        given(userRepository.save(anyValue())).willAnswer { (it.arguments[0] as User).also { user -> user.id = 11 } }

        // when
        val result = testee.register(registration)

        // then
        assertThat(result).isEqualTo(11)
        val captor = argumentCaptor<User>()
        then(userRepository).should().save(captureValue(captor))
        val saved = captor.value
        assertThat(saved.name).isEqualTo("Doe")
        assertThat(saved.firstName).isEqualTo("John")
        assertThat(saved.email).isEqualTo("j@d.be")
        assertThat(saved.birthdate).isEqualTo(LocalDate.of(2015, 6, 1))
        assertThat(saved.mobile).isEqualTo("0471234567")
        assertThat(saved.sex).isEqualTo(Sex.MALE)
        assertThat(saved.hasReduction).isTrue()
        assertThat(saved.addresses).singleElement().satisfies({
            assertThat(it.street).isEqualTo("Kerkstraat")
            assertThat(it.town).isEqualTo("Lebbeke")
        })
    }

    @Test
    fun `should return sibling ids`() {
        // given
        val user = user().id(1).build()
        given(userRepository.findById(1)).willReturn(Optional.of(user))
        given(siblingRepository.getByUser(user)).willReturn(
            listOf(SiblingRelation(user, user().id(2).build()), SiblingRelation(user, user().id(3).build()))
        )

        // when
        val result = testee.siblingIdsOf(1)

        // then
        assertThat(result).containsExactly(2, 3)
    }

    @Test
    fun `should return no sibling ids when user is unknown`() {
        // given
        given(userRepository.findById(1)).willReturn(Optional.empty())

        // when
        val result = testee.siblingIdsOf(1)

        // then
        assertThat(result).isEmpty()
        then(siblingRepository).shouldHaveNoInteractions()
    }

    @Test
    fun `should pass the user profile to the registration acceptor when accepting a registration`() {
        // given
        val user = user().id(1).name("Doe").build()
        given(userRepository.findById(1)).willReturn(Optional.of(user))

        // when
        testee.acceptRegistration(1)

        // then
        then(registrationAcceptor).should().accept(argThatValue<UserProfile> { it.id == 1 && it.name == "Doe" })
    }

    @Test
    fun `should map every profile field and address when finding a profile`() {
        // given
        val home = address().externalId("a-1").subPremise("b").description("home").postalAddress().build()
        val user = user().id(3).username(USERNAME).externalId("ext-1").memberId("123").name("Doe").firstName("John")
            .email("j@d.be").birthdate(LocalDate.of(2015, 6, 1)).sex(Sex.MALE).mobile("0470").accountNo("BE00")
            .nis("15060112383").hasHandicap().hasReduction().addresses(home).build()
        given(userRepository.findById(3)).willReturn(Optional.of(user))

        // when
        val result = testee.findProfile(3)

        // then
        assertThat(result).isEqualTo(UserProfile(
            3, USERNAME, "ext-1", "123", "Doe", "John", "j@d.be", LocalDate.of(2015, 6, 1), Sex.MALE, "0470", "BE00",
            "15060112383", true, true,
            listOf(ExternalAddress("a-1", home.street, home.number, "b", home.zipcode, home.town, home.country, true, "home"))
        ))
    }

    @Test
    fun `should return null profile when user is unknown`() {
        // given
        given(userRepository.findById(99)).willReturn(Optional.empty())

        // when
        val result = testee.findProfile(99)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should find profile by username when username exists`() {
        // given
        given(userRepository.findByUsername(USERNAME)).willReturn(user().id(3).username(USERNAME).build())

        // when
        val result = testee.findProfileByUsername(USERNAME)

        // then
        assertThat(result!!.id).isEqualTo(3)
    }

    @Test
    fun `should return null profile when username is unknown`() {
        // given
        given(userRepository.findByUsername(USERNAME)).willReturn(null)

        // when
        val result = testee.findProfileByUsername(USERNAME)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should key profiles by id when finding several`() {
        // given
        given(userRepository.findAllById(listOf(1, 2))).willReturn(listOf(user().id(1).build(), user().id(2).build()))

        // when
        val result = testee.findProfiles(listOf(1, 2))

        // then
        assertThat(result).containsOnlyKeys(1, 2)
    }

    @Test
    fun `should map every user when finding all profiles`() {
        // given
        given(userRepository.findAll()).willReturn(listOf(user().id(1).build(), user().id(2).build()))

        // when
        val result = testee.findAllProfiles()

        // then
        assertThat(result).extracting("id").containsExactly(1, 2)
    }

    @Test
    fun `should return id when name, first name and email match`() {
        // given
        given(userRepository.findByNameAndFirstNameAndEmail("Doe", "John", "j@d.be")).willReturn(user().id(3).build())

        // when
        val result = testee.findIdByNameFirstNameAndEmail("Doe", "John", "j@d.be")

        // then
        assertThat(result).isEqualTo(3)
    }

    @Test
    fun `should return null id when name, first name and email match nobody`() {
        // given
        given(userRepository.findByNameAndFirstNameAndEmail("Doe", "John", "j@d.be")).willReturn(null)

        // when
        val result = testee.findIdByNameFirstNameAndEmail("Doe", "John", "j@d.be")

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return the created id when created from external data`() {
        // given
        val data = externalUserData().build()
        given(createUserFromExternalData.execute(data)).willReturn(11)

        // when
        val result = testee.createFromExternal(data)

        // then
        assertThat(result).isEqualTo(11)
    }

    @Test
    fun `should save user with login names and today as birthdate when created from login`() {
        // given
        val details = userDetails().username("jdoe").firstName("John").lastName("Doe").email("john@doe.com").build()
        given(userRepository.save(anyValue())).willAnswer { (it.arguments[0] as User).also { user -> user.id = 11 } }

        // when
        val result = testee.createFromLogin(details)

        // then
        assertThat(result).isEqualTo(11)
        val captor = argumentCaptor<User>()
        then(userRepository).should().save(captureValue(captor))
        assertThat(captor.value).extracting("name", "firstName", "email", "username", "birthdate")
            .containsExactly("Doe", "John", "john@doe.com", "jdoe", LocalDate.now())
    }

    @Test
    fun `should delegate to apply external user data when applying external data`() {
        // given
        val update = externalUserUpdate().mobile("0470").build()

        // when
        testee.applyExternalData(3, update)

        // then
        then(applyExternalUserData).should().execute(3, update)
    }

    @Test
    fun `should save the external id when linking an external id`() {
        // given
        val user = user().id(3).build()
        given(userRepository.findById(3)).willReturn(Optional.of(user))

        // when
        testee.linkExternalId(3, "ext-1")

        // then
        assertThat(user.externalId).isEqualTo("ext-1")
        then(userRepository).should().save(user)
    }

    @Test
    fun `should fail when linking an external id to an unknown user`() {
        // given
        given(userRepository.findById(3)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.linkExternalId(3, "ext-1") }.isInstanceOf(UserNotFoundException::class.java)
    }

    @Test
    fun `should save the member id when setting a member id`() {
        // given
        val user = user().id(3).memberId("old").build()
        given(userRepository.findById(3)).willReturn(Optional.of(user))

        // when
        testee.setMemberId(3, "new")

        // then
        assertThat(user.memberId).isEqualTo("new")
        then(userRepository).should().save(user)
    }

    @Test
    fun `should announce the deletion before deleting the user when unregistered`() {
        // given
        val user = user().id(1).build()
        given(userRepository.getReferenceById(1)).willReturn(user)

        // when
        testee.deleteUnregistered(1)

        // then
        val inOrder = inOrder(eventPublisher, userRepository)
        then(eventPublisher).should(inOrder).publishEvent(UserDeleting(1))
        then(userRepository).should(inOrder).delete(user)
    }

    @Test
    fun `should refuse to delete user with username`() {
        // given
        val user = user().id(1).username(USERNAME).build()
        given(userRepository.getReferenceById(1)).willReturn(user)

        // when / then
        assertThatThrownBy { testee.deleteUnregistered(1) }.isInstanceOf(IllegalStateException::class.java)
        then(userRepository).should(never()).delete(anyValue())
        then(eventPublisher).shouldHaveNoInteractions()
    }

    @Test
    fun `should return the medical status of the user's medical record`() {
        // given
        val user = user().id(1).build()
        val record = medicalRecord().user(user).lastModifiedDate(LocalDateTime.now().minusMonths(2)).build()
        given(userRepository.findById(1)).willReturn(Optional.of(user))
        given(medicalRecordRepository.findMedicalRecordByUser(user)).willReturn(record)

        // when
        val result = testee.findMedicalStatus(1)

        // then
        assertThat(result).isEqualTo(MedicalStatus(record.lastModifiedDate, record.isUpToDate))
    }

    @Test
    fun `should return no medical status when the user has no medical record`() {
        // given
        val user = user().id(1).build()
        given(userRepository.findById(1)).willReturn(Optional.of(user))
        given(medicalRecordRepository.findMedicalRecordByUser(user)).willReturn(null)

        // when
        val result = testee.findMedicalStatus(1)

        // then
        assertThat(result).isNull()
    }

    @Test
    fun `should return no medical status when the user is unknown`() {
        // given
        given(userRepository.findById(1)).willReturn(Optional.empty())

        // when
        val result = testee.findMedicalStatus(1)

        // then
        assertThat(result).isNull()
        then(medicalRecordRepository).shouldHaveNoInteractions()
    }

    companion object {
        private const val USERNAME = "jdoe"
    }
}
