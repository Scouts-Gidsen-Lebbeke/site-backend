package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.web.dto.ExternalMemberTestMother.externalMember
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class FixNoActiveMembershipTest {

    @Mock
    lateinit var removeAllExternalFunctions: RemoveAllExternalFunctions
    @InjectMocks
    lateinit var testee: FixNoActiveMembership

    @Test
    fun `should remove all external functions of a member without membership`() {
        // given
        val member = externalMember().build()

        // when
        testee.execute(member)

        // then
        then(removeAllExternalFunctions).should().execute(member)
    }
}
