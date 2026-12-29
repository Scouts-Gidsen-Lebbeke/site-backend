package be.sgl.backend.people.application.usecase

import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalAddressTestMother.externalAddress
import be.sgl.backend.people.ExternalContactDataTestMother.externalContactData
import be.sgl.backend.people.ExternalUserUpdateTestMother.externalUserUpdate
import be.sgl.backend.people.domain.entity.Contact
import be.sgl.backend.people.domain.entity.ContactTestMother.contact
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.people.domain.repository.ContactRepository
import be.sgl.backend.people.domain.repository.UserRepository
import be.sgl.backend.shared.address.AddressTestMother.address
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.times
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class ApplyExternalUserDataTest {

    @Mock
    lateinit var userRepository: UserRepository
    @Mock
    lateinit var contactRepository: ContactRepository
    @InjectMocks
    lateinit var testee: ApplyExternalUserData

    @Test
    fun `should set mobile, account and member id when user has a username`() {
        // given
        val user = user().id(USER_ID).username("jdoe").memberId("old").build()
        val update = externalUserUpdate().mobile("0470").accountNo("BE00").memberId("new").build()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))

        // when
        testee.execute(USER_ID, update)

        // then
        assertThat(user).extracting("mobile", "accountNo", "memberId").containsExactly(update.mobile, update.accountNo, update.memberId)
        then(userRepository).should().save(user)
    }

    @Test
    fun `should keep member id when user has no username`() {
        // given
        val user = user().id(USER_ID).memberId("old").build()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))

        // when
        testee.execute(USER_ID, externalUserUpdate().memberId("new").build())

        // then
        assertThat(user.memberId).isEqualTo("old")
    }

    @Test
    fun `should update matching address and add unknown one when external addresses arrive`() {
        // given
        val known = address().externalId("a-1").street("Oud").subPremise("b").build()
        val user = user().id(USER_ID).addresses(known).build()
        val update = externalUserUpdate().addresses(
            externalAddress().externalId("a-1").street("Nieuw").subPremise(null).build(),
            externalAddress().externalId("a-2").street("Ander").subPremise("c").postalAddress().build()
        ).build()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))

        // when
        testee.execute(USER_ID, update)

        // then
        assertThat(user.addresses).hasSize(2).first().isSameAs(known)
        assertThat(known.street).isEqualTo("Nieuw")
        assertThat(known.subPremise).isNull()
        assertThat(user.addresses.last()).extracting("externalId", "street", "subPremise", "postalAdress")
            .containsExactly("a-2", "Ander", "c", true)
    }

    @Test
    fun `should match contact by external id before name when both exist`() {
        // given
        val user = user().id(USER_ID).build()
        val sameName = contact().id(4).user(user).firstName("Papa").name("Doe").build()
        val linked = contact().id(5).user(user).externalId("c-1").firstName("Old").build()
        val captor = argumentCaptor<Contact>()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))
        given(contactRepository.findContactsByUser(user)).willReturn(listOf(sameName, linked))

        // when
        testee.execute(USER_ID, externalUserUpdate().contacts(
            externalContactData().externalId("c-1").firstName("Papa").name("Doe").build()).build())

        // then
        then(contactRepository).should().save(captureValue(captor))
        assertThat(captor.value).isSameAs(linked)
        assertThat(linked.firstName).isEqualTo("Papa")
    }

    @Test
    fun `should link unlinked contact with same first and last name when no external id matches`() {
        // given
        val user = user().id(USER_ID).build()
        val unlinked = contact().id(5).user(user).firstName("Papa").name("Doe").build()
        val captor = argumentCaptor<Contact>()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))
        given(contactRepository.findContactsByUser(user)).willReturn(listOf(unlinked))

        // when
        testee.execute(USER_ID, externalUserUpdate().contacts(
            externalContactData().externalId("c-1").firstName("Papa").name("Doe").build()).build())

        // then
        then(contactRepository).should().save(captureValue(captor))
        assertThat(captor.value).isSameAs(unlinked)
        assertThat(unlinked.externalId).isEqualTo("c-1")
    }

    @Test
    fun `should delete unmatched linked contacts and keep local ones when sync ends`() {
        // given
        val user = user().id(USER_ID).build()
        val removed = contact().id(5).user(user).externalId("c-gone").build()
        val local = contact().id(6).user(user).firstName("Oma").build()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))
        given(contactRepository.findContactsByUser(user)).willReturn(listOf(removed, local))

        // when
        testee.execute(USER_ID, externalUserUpdate().build())

        // then
        then(contactRepository).should().deleteAll(listOf(removed))
    }

    @Test
    fun `should create contact when nothing matches`() {
        // given
        val user = user().id(USER_ID).build()
        val other = contact().id(5).user(user).firstName("Oma").build()
        val data = externalContactData().externalId("c-1").firstName("Papa").name("Doe").role(ContactRole.FATHER)
            .mobile("0470").email("p@doe.com").build()
        val captor = argumentCaptor<Contact>()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))
        given(contactRepository.findContactsByUser(user)).willReturn(listOf(other))

        // when
        testee.execute(USER_ID, externalUserUpdate().contacts(data).build())

        // then
        then(contactRepository).should().save(captureValue(captor))
        assertThat(captor.value).isNotSameAs(other)
        assertThat(captor.value).extracting("externalId", "firstName", "name", "role", "mobile", "email", "user")
            .containsExactly(data.externalId, data.firstName, data.name, data.role, data.mobile, data.email, user)
    }

    @Test
    fun `should link contact address by external address id when known`() {
        // given
        val user = user().id(USER_ID).build()
        val captor = argumentCaptor<Contact>()
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user))

        // when
        testee.execute(USER_ID, externalUserUpdate()
            .addresses(externalAddress().externalId("a-1").build())
            .contacts(externalContactData().externalId("c-1").addressExternalId("a-1").build(),
                externalContactData().externalId("c-2").addressExternalId("unknown").build())
            .build())

        // then
        then(contactRepository).should(times(2)).save(captureValue(captor))
        assertThat(captor.allValues.first().address).isSameAs(user.addresses.single())
        assertThat(captor.allValues.last().address).isNull()
    }

    @Test
    fun `should fail when user is unknown`() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty())

        // when / then
        assertThatThrownBy { testee.execute(USER_ID, externalUserUpdate().build()) }.isInstanceOf(UserNotFoundException::class.java)
    }

    companion object {
        private const val USER_ID = 3
    }
}
