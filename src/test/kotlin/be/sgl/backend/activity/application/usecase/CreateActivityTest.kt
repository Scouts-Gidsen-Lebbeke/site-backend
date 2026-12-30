package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.Activity
import be.sgl.backend.activity.domain.entity.ActivityRestrictionTestMother.activityRestriction
import be.sgl.backend.activity.domain.entity.RegistrableTestMother.activity
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.CreateOrUpdateActivityRequestTestMother.activityRequest
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.organization.BranchSummary
import be.sgl.backend.shared.util.anyValue
import be.sgl.backend.shared.util.argThatValue
import be.sgl.backend.shared.util.argumentCaptor
import be.sgl.backend.shared.util.captureValue
import java.time.LocalDateTime
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class CreateActivityTest {

    @Mock
    lateinit var activityRepository: ActivityRepository
    @Mock(strictness = Mock.Strictness.LENIENT)
    lateinit var branchApi: BranchApi
    @InjectMocks
    lateinit var testee: CreateActivity

    private val now = LocalDateTime.now()

    private fun givenSaveReturnsArgument() {
        given(activityRepository.save(anyValue<Activity>())).willAnswer { it.getArgument<Activity>(0).also { a -> a.id = a.id ?: 1 } }
    }

    @BeforeEach
    fun knowEveryBranch() {
        given(branchApi.findSummaries(anyValue())).willAnswer { invocation ->
            invocation.getArgument<Collection<Int>>(0).associateWith { BranchSummary(it, "branch$it", "branch$it.png") }
        }
    }

    @Test
    fun `should create the restrictions anew and link them to the new activity`() {
        // given
        val request = activityRequest().restrictions(activityRestriction().id(7).build()).build()
        givenSaveReturnsArgument()

        // when
        testee.execute(request)

        // then
        then(activityRepository).should().save(argThatValue<Activity> { activity ->
            activity.restrictions.single().let { it.id == null && it.activity === activity }
        })
    }

    @Test
    fun `should fail when the closing date is already in the past`() {
        // given
        val request = activityRequest().open(now.minusDays(10)).closed(now.minusDays(1)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("New activities cannot be closed for registrations yet!")
    }

    @Test
    fun `should fail when registrations close before they open`() {
        // given
        val request = activityRequest().open(now.plusDays(5)).closed(now.plusDays(5)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The closure of registrations should be after the opening of registrations!")
    }

    @Test
    fun `should fail when the activity starts before registrations close`() {
        // given
        val request = activityRequest().closed(now.plusDays(10)).start(now.plusDays(10)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The start date of an activity should be after the closure of registrations!")
    }

    @Test
    fun `should fail when the activity ends before it starts`() {
        // given
        val request = activityRequest().start(now.plusDays(20)).end(now.plusDays(20)).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("The start date of an activity should be before its end date!")
    }

    @Test
    fun `should save the activity with its restrictions linked to it`() {
        // given
        val request = activityRequest().build()
        givenSaveReturnsArgument()
        val captor = argumentCaptor<Activity>()

        // when
        val result = testee.execute(request)

        // then
        then(activityRepository).should().save(captureValue(captor))
        val saved = captor.value
        assertThat(saved.restrictions).hasSize(request.restrictions.size)
            .allSatisfy { assertThat(it.activity).isSameAs(saved) }
        assertThat(result.name).isEqualTo(request.name)
    }

    @Test
    fun `should reject invalid restrictions for the same branch`() {
        // given
        val branchId = 5
        val request = activityRequest().restrictions(
            activityRestriction().id(1).branchId(branchId).name("weekend").build(),
            activityRestriction().id(2).branchId(branchId).build()
        ).build()

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("All restrictions should be named")
    }

    @Test
    fun `should reject a new activity when a restriction names an unknown branch`() {
        // given
        val request = activityRequest().restrictions(activityRestriction().branchId(UNKNOWN_BRANCH).build()).build()
        given(branchApi.findSummaries(listOf(UNKNOWN_BRANCH))).willReturn(emptyMap())

        // when / then
        assertThatThrownBy { testee.execute(request) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Unknown branch(es) [$UNKNOWN_BRANCH] in the activity restrictions!")
        then(activityRepository).shouldHaveNoInteractions()
    }

    companion object {
        private const val UNKNOWN_BRANCH = 99
    }
}
