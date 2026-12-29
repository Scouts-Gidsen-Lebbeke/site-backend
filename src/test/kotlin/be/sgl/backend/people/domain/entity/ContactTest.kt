package be.sgl.backend.people.domain.entity

import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalContactDataTestMother.externalContactData
import be.sgl.backend.people.domain.entity.ContactTestMother.contact
import be.sgl.backend.people.domain.entity.UserTestMother.user
import be.sgl.backend.shared.address.AddressTestMother.address
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ContactTest {

    @Test
    fun `should copy the external contact data and link the user when updated from external data`() {
        // given
        val user = user().id(3).build()
        val data = externalContactData().externalId("c-1").firstName("Papa").name("Doe").role(ContactRole.FATHER)
            .mobile("0470").email("p@doe.com").build()
        val testee = contact().build()

        // when
        testee.updateFrom(data, user)

        // then
        assertThat(testee).extracting("externalId", "firstName", "name", "role", "mobile", "email", "user")
            .containsExactly(data.externalId, data.firstName, data.name, data.role, data.mobile, data.email, user)
    }

    @Test
    fun `should link the user address with the same external id when updated from external data`() {
        // given
        val known = address().externalId("a-1").build()
        val user = user().addresses(address().externalId("a-2").build(), known).build()
        val testee = contact().address(address().build()).build()

        // when
        testee.updateFrom(externalContactData().addressExternalId("a-1").build(), user)

        // then
        assertThat(testee.address).isSameAs(known)
    }

    @Test
    fun `should clear the address when no user address has the external address id`() {
        // given
        val user = user().addresses(address().externalId("a-2").build()).build()
        val testee = contact().address(address().build()).build()

        // when
        testee.updateFrom(externalContactData().addressExternalId("unknown").build(), user)

        // then
        assertThat(testee.address).isNull()
    }
}
