package be.sgl.backend.people.application.usecase

import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalAddressTestMother.externalAddress
import be.sgl.backend.people.ExternalContactDataTestMother.externalContactData
import be.sgl.backend.people.ExternalUserDataTestMother.externalUserData
import be.sgl.backend.people.domain.entity.Contact
import be.sgl.backend.people.domain.entity.User
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.Sex
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDate

@ExtendWith(MockitoExtension::class)
class CreateUserFromExternalDataTest {

    @Mock
    lateinit var userRepository: UserRepository
    @Mock
    lateinit var contactRepository: ContactRepository
    @InjectMocks
    lateinit var testee: CreateUserFromExternalData

    private fun stubSave() {
        given(userRepository.save(anyValue<User>())).willAnswer { (it.arguments[0] as User).apply { id = USER_ID } }
    }

    @Test
    fun `should save user with addresses and contacts when created from external data`() {
        // given
        val address = externalAddress().externalId("a-1").street("Kerkstraat").subPremise("b").postalAddress().build()
        val contactData = externalContactData().externalId("c-1").firstName("Mama").role(ContactRole.MOTHER)
            .addressExternalId("a-1").mobile("0470").build()
        val data = externalUserData().externalId("ext-1").username("jdoe").name("Doe").firstName("John").email("john@doe.com")
            .sex(Sex.FEMALE).birthdate(LocalDate.of(2010, 5, 5)).mobile("0470").accountNo("BE00").hasHandicap().hasReduction()
            .memberId("123").addresses(address).contacts(contactData).build()
        val userCaptor = argumentCaptor<User>()
        val contactCaptor = argumentCaptor<Contact>()
        stubSave()

        // when
        testee.execute(data)

        // then
        then(userRepository).should().save(captureValue(userCaptor))
        val user = userCaptor.value
        assertThat(user).extracting("externalId", "username", "name", "firstName", "email", "sex", "birthdate", "mobile",
            "accountNo", "hasHandicap", "hasReduction", "memberId")
            .containsExactly(data.externalId, data.username, data.name, data.firstName, data.email, data.sex, data.birthdate,
                data.mobile, data.accountNo, true, true, data.memberId)
        assertThat(user.addresses.single()).extracting("externalId", "street", "number", "subPremise", "zipcode", "town", "country", "postalAdress")
            .containsExactly(address.externalId, address.street, address.number, address.subPremise, address.zipcode,
                address.town, address.country, true)
        then(contactRepository).should().save(captureValue(contactCaptor))
        assertThat(contactCaptor.value).extracting("externalId", "firstName", "role", "mobile", "user")
            .containsExactly(contactData.externalId, contactData.firstName, contactData.role, contactData.mobile, user)
        assertThat(contactCaptor.value.address).isSameAs(user.addresses.single())
    }

    @Test
    fun `should return new user id when saved`() {
        // given
        stubSave()

        // when
        val result = testee.execute(externalUserData().build())

        // then
        assertThat(result).isEqualTo(USER_ID)
    }

    companion object {
        private const val USER_ID = 7
    }
}
