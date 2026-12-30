package be.sgl.backend.activity.application

import be.sgl.backend.activity.domain.repository.ActivityRegistrationRepository
import be.sgl.backend.activity.domain.repository.ActivityRepository
import be.sgl.backend.activity.web.dto.ActivityBaseDTO
import be.sgl.backend.activity.web.dto.ActivityDTO
import be.sgl.backend.activity.web.dto.ActivityResult
import be.sgl.backend.shared.exception.ActivityNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service

@Service
class ActivityService(
    private val activityRepository: ActivityRepository,
    private val registrationRepository: ActivityRegistrationRepository,
    private val activityDtoAssembler: ActivityDtoAssembler
) {

    private val logger = KotlinLogging.logger {}

    fun getAllActivities(): List<ActivityResult> {
        logger.debug { "Fetching all activities" }
        return activityRepository.findAllRecentFirst()
            .map { ActivityResult.of(it, registrationRepository.getPaidRegistrationPricesByActivity(it)) }
    }

    fun getVisibleActivities(): List<ActivityBaseDTO> {
        logger.debug { "Fetching all visible activities" }
        return activityRepository.findAllVisibleActivities().map(ActivityBaseDTO::of)
    }

    fun getActivityDTOById(id: Int): ActivityDTO {
        logger.debug { "Fetching activity #$id" }
        val activity = activityRepository.findById(id).orElseThrow { ActivityNotFoundException() }
        return activityDtoAssembler.toDto(activity)
    }
}
