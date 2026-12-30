package be.sgl.backend.belcotax.application.usecase

import be.sgl.backend.activity.ActivityRegistrationSummaryTestMother.activityRegistrationSummary
import be.sgl.backend.people.ContactSummaryTestMother.contactSummary
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummaryTestMother.userSummary
import be.sgl.backend.setting.SettingApi
import be.sgl.backend.shared.address.AddressTestMother.address
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime

@ExtendWith(MockitoExtension::class)
class FilterIntoValidFormDataTest {

    @Mock
    lateinit var settingApi: SettingApi
    @Mock
    lateinit var userApi: UserApi
    @InjectMocks
    lateinit var testee: FilterIntoValidFormData

    private val year = 2025
    private val defaultRate = 14.4
    private val postalAddress = address().street("Postweg").postalAddress().build()

    private fun registrations(count: Int) = (1..count).map {
        activityRegistrationSummary().id(it).start(LocalDateTime.of(year, it, 1, 10, 0)).end(LocalDateTime.of(year, it, 3, 10, 0)).build()
    }

    @Nested
    inner class WhenUserDataIsIncomplete {

        @Test
        fun `should return no forms when user has no nis`() {
            // given
            val user = userSummary().homeAddress(postalAddress).build()

            // when
            val forms = testee.execute(user, registrations(1))

            // then
            assertThat(forms).isEmpty()
            then(userApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should return no forms when user has no postal address`() {
            // given
            val user = userSummary().nis("15031512383").build()

            // when
            val forms = testee.execute(user, registrations(1))

            // then
            assertThat(forms).isEmpty()
            then(userApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should return no forms when user has no parent with nis`() {
            // given
            val user = userSummary().nis("15031512383").homeAddress(postalAddress).build()
            given(userApi.findContactsWithNis(user.id)).willReturn(emptyList())

            // when
            val forms = testee.execute(user, registrations(1))

            // then
            assertThat(forms).isEmpty()
            then(settingApi).shouldHaveNoInteractions()
        }
    }

    @Nested
    inner class WhenUserDataIsComplete {

        private val user = userSummary().nis("15031512383").homeAddress(postalAddress).build()
        private val parent = contactSummary().build()

        @Test
        fun `should create one form linked to the postal address and first parent when there is one registration`() {
            // given
            val otherParent = contactSummary().name("otherContactName").build()
            val registrations = registrations(1)
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent, otherParent))
            given(settingApi.getOrDefault("DISPATCH_RATE_$year", defaultRate)).willReturn(defaultRate)

            // when
            val forms = testee.execute(user, registrations)

            // then
            assertThat(forms).singleElement().satisfies({ form ->
                assertThat(form.user).isEqualTo(user)
                assertThat(form.address).isEqualTo(postalAddress)
                assertThat(form.parent).isEqualTo(parent)
                assertThat(form.activity1).isEqualTo(registrations[0])
                assertThat(form.activity2).isNull()
                assertThat(form.activity3).isNull()
                assertThat(form.activity4).isNull()
                assertThat(form.rate).isEqualTo(defaultRate)
            })
        }

        @Test
        fun `should group four registrations on a single form when there are exactly four registrations`() {
            // given
            val registrations = registrations(4)
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent))
            given(settingApi.getOrDefault("DISPATCH_RATE_$year", defaultRate)).willReturn(defaultRate)

            // when
            val forms = testee.execute(user, registrations)

            // then
            assertThat(forms).singleElement().satisfies({ form ->
                assertThat(listOf(form.activity1, form.activity2, form.activity3, form.activity4)).isEqualTo(registrations)
            })
        }

        @Test
        fun `should start a new form with a new sequence number when there are more than four registrations`() {
            // given
            val registrations = registrations(5)
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent))
            given(settingApi.getOrDefault("DISPATCH_RATE_$year", defaultRate)).willReturn(defaultRate)

            // when
            val forms = testee.execute(user, registrations)

            // then
            assertThat(forms).hasSize(2)
            assertThat(forms[1].activity1).isEqualTo(registrations[4])
            assertThat(forms[1].activity2).isNull()
            assertThat(forms.map { it.id.substringAfterLast("-") }).containsExactly("1", "2")
        }

        @Test
        fun `should use the configured dispatch rate of the activity year when one is configured`() {
            // given
            val configuredRate = 16.1
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent))
            given(settingApi.getOrDefault("DISPATCH_RATE_$year", defaultRate)).willReturn(configuredRate)

            // when
            val forms = testee.execute(user, registrations(1))

            // then
            assertThat(forms).singleElement().extracting { it.rate }.isEqualTo(configuredRate)
        }

        @Test
        fun `should return no forms when there are no registrations`() {
            // given

            // when
            val forms = testee.execute(user, emptyList())

            // then
            assertThat(forms).isEmpty()
            then(settingApi).shouldHaveNoInteractions()
        }

        @Test
        fun `should order the activities by start when registrations are unordered`() {
            // given
            val registrations = registrations(3)
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent))
            given(settingApi.getOrDefault("DISPATCH_RATE_$year", defaultRate)).willReturn(defaultRate)

            // when
            val forms = testee.execute(user, registrations.reversed())

            // then
            assertThat(forms).singleElement().satisfies({ form ->
                assertThat(listOf(form.activity1, form.activity2, form.activity3)).isEqualTo(registrations)
            })
        }

        @Test
        fun `should use the 2026 default rate when none is configured`() {
            // given
            val defaultRateOf2026 = 17.3
            val start = LocalDateTime.of(2026, 7, 1, 10, 0)
            val registration = activityRegistrationSummary().start(start).end(start.plusDays(2)).build()
            given(userApi.findContactsWithNis(user.id)).willReturn(listOf(parent))
            given(settingApi.getOrDefault("DISPATCH_RATE_2026", defaultRateOf2026)).willReturn(defaultRateOf2026)

            // when
            val forms = testee.execute(user, listOf(registration))

            // then
            assertThat(forms).singleElement().extracting { it.rate }.isEqualTo(defaultRateOf2026)
        }
    }
}
