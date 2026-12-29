package be.sgl.backend.membership.application

import be.sgl.backend.membership.domain.repository.MembershipRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class RegistrationRequestClaimTest {

    @Mock
    lateinit var membershipRepository: MembershipRepository
    @InjectMocks
    lateinit var testee: RegistrationRequestClaim

    @Test
    fun `should claim when one row was updated`() {
        // given
        given(membershipRepository.claimRegistrationRequest(3)).willReturn(1)

        // when
        val claimed = testee.claim(3)

        // then
        assertThat(claimed).isTrue()
    }

    @Test
    fun `should not claim when no row was updated`() {
        // given
        given(membershipRepository.claimRegistrationRequest(3)).willReturn(0)

        // when
        val claimed = testee.claim(3)

        // then
        assertThat(claimed).isFalse()
    }
}
