package be.sgl.backend.organization.application

import be.sgl.backend.setting.SettingId
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserSummary
import be.sgl.backend.shared.Sex
import java.time.LocalDate
import be.sgl.backend.shared.exception.IncompleteConfigurationException
import be.sgl.backend.shared.image.ImageService
import be.sgl.backend.shared.image.ImageService.ImageDirectory.ORGANIZATION
import be.sgl.backend.setting.SettingApi
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import java.io.File

@ExtendWith(MockitoExtension::class)
class GetRepresentativeForOwnerTest {

    @Mock
    lateinit var settingApi: SettingApi
    @Mock
    lateinit var userApi: UserApi
    @Mock
    lateinit var imageService: ImageService
    @InjectMocks
    lateinit var testee: GetRepresentativeForOwner

    private val username = "representative"
    private val defaultTitle = "Vertegenwoordiger"
    private val signatureFileName = "signature.png"
    private val userId = 5
    private val summary = UserSummary(userId, username, "Peeters", "An", "an@corp.com", LocalDate.of(1990, 1, 1), Sex.FEMALE, 0, false, null, null, null)

    private fun givenRepresentativeUser() {
        given(settingApi.get(SettingId.REPRESENTATIVE_USERNAME.name)).willReturn(username)
        given(userApi.findIdByUsername(username)).willReturn(userId)
        given(userApi.findSummary(userId)).willReturn(summary)
    }

    @Test
    fun `should throw when no representative is configured`() {
        // given
        given(settingApi.get(SettingId.REPRESENTATIVE_USERNAME.name)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("No representative configured for organization!")
    }

    @Test
    fun `should throw when no signature is configured`() {
        // given
        givenRepresentativeUser()
        given(settingApi.getOrDefault(SettingId.REPRESENTATIVE_TITLE.name, defaultTitle)).willReturn(defaultTitle)
        given(settingApi.get(SettingId.REPRESENTATIVE_SIGNATURE.name)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("No signature configured for organization!")
    }

    @Test
    fun `should throw when the signature image does not exist`() {
        // given
        givenRepresentativeUser()
        given(settingApi.getOrDefault(SettingId.REPRESENTATIVE_TITLE.name, defaultTitle)).willReturn(defaultTitle)
        given(settingApi.get(SettingId.REPRESENTATIVE_SIGNATURE.name)).willReturn(signatureFileName)
        given(imageService.get(signatureFileName, ORGANIZATION)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("No valid signature configured for organization!")
    }

    @Test
    fun `should return the representative with its configured title and signature`() {
        // given
        val title = "Voorzitter"
        val signature = File(signatureFileName)
        givenRepresentativeUser()
        given(settingApi.getOrDefault(SettingId.REPRESENTATIVE_TITLE.name, defaultTitle)).willReturn(title)
        given(settingApi.get(SettingId.REPRESENTATIVE_SIGNATURE.name)).willReturn(signatureFileName)
        given(imageService.get(signatureFileName, ORGANIZATION)).willReturn(signature)

        // when
        val result = testee.execute()

        // then
        assertThat(result.fullName).isEqualTo("An Peeters")
        assertThat(result.title).isEqualTo(title)
        assertThat(result.signature).isEqualTo(signature)
    }

    @Test
    fun `should throw when the representative user does not exist`() {
        // given
        given(settingApi.get(SettingId.REPRESENTATIVE_USERNAME.name)).willReturn(username)
        given(userApi.findIdByUsername(username)).willReturn(null)

        // when / then
        assertThatThrownBy { testee.execute() }
            .isInstanceOf(IncompleteConfigurationException::class.java)
            .hasMessage("Representative $username does not exist!")
    }
}
