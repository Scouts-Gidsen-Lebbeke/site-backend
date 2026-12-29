package be.sgl.backend.membership.application

import be.sgl.backend.membership.domain.entity.MembershipPeriod
import be.sgl.backend.membership.domain.entity.MembershipRestriction
import be.sgl.backend.membership.domain.repository.MembershipPeriodRepository
import be.sgl.backend.membership.domain.repository.MembershipRepository
import be.sgl.backend.membership.web.dto.CreateOrUpdateMembershipPeriodRequest
import be.sgl.backend.membership.web.dto.MembershipPeriodDTO
import be.sgl.backend.membership.web.dto.MembershipPeriodResult
import be.sgl.backend.organization.BranchApi
import be.sgl.backend.shared.exception.MembershipPeriodNotFoundException
import mu.KotlinLogging
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
class MembershipPeriodService(
    private val periodRepository: MembershipPeriodRepository,
    private val membershipRepository: MembershipRepository,
    private val branchApi: BranchApi
) {

    private val logger = KotlinLogging.logger {}

    fun getAllMembershipPeriods(): List<MembershipPeriodResult> {
        logger.debug { "Fetching all activities" }
        return periodRepository.findAllRecentFirst()
            .map { MembershipPeriodResult(it, membershipRepository.getPaidByPeriod(it)) }
    }

    fun getMembershipPeriodDTOById(id: Int): MembershipPeriodDTO {
        return toDto(getPeriodById(id))
    }

    fun getCurrentMembershipPeriod(): MembershipPeriodDTO {
        return toDto(periodRepository.getActivePeriod())
    }

    fun createPeriod(request: CreateOrUpdateMembershipPeriodRequest): MembershipPeriodDTO {
        val newPeriod = request.toEntity()
        linkRestrictions(newPeriod)
        validateRestrictions(newPeriod.restrictions)
        return toDto(periodRepository.save(newPeriod))
    }

    fun updatePeriod(id: Int, request: CreateOrUpdateMembershipPeriodRequest): MembershipPeriodDTO {
        val periodToUpdate = getPeriodById(id)
        val periodFromDto = request.toEntity()
        if (periodToUpdate.start.isAfter(LocalDate.now())) {
            linkRestrictions(periodFromDto)
            validateRestrictions(periodFromDto.restrictions)
            periodToUpdate.start = periodFromDto.start
            periodToUpdate.end = periodFromDto.end
            periodToUpdate.price = periodFromDto.price
            periodToUpdate.reductionFactor = periodFromDto.reductionFactor
            periodToUpdate.siblingReduction = periodFromDto.siblingReduction
            periodToUpdate.restrictions.clear()
            periodToUpdate.restrictions.addAll(periodFromDto.restrictions)
            linkRestrictions(periodToUpdate)
        }
        periodToUpdate.registrationLimit = periodFromDto.registrationLimit
        return toDto(periodRepository.save(periodToUpdate))
    }

    private fun toDto(period: MembershipPeriod): MembershipPeriodDTO {
        val branches = branchApi.findSummaries(period.restrictions.mapNotNull { it.branchId }.toSet())
        return MembershipPeriodDTO.of(period, branches)
    }

    private fun getPeriodById(id: Int): MembershipPeriod {
        return periodRepository.findById(id).orElseThrow { MembershipPeriodNotFoundException() }
    }

    private fun linkRestrictions(period: MembershipPeriod) {
        period.restrictions.forEach { it.period = period }
    }

    fun validateRestrictions(restrictions: List<MembershipRestriction>) {
        // TODO: validate overlaps and futureness
        restrictions.onEach { it.validate() }.filter { it.branchId != null }.groupBy { it.branchId }.forEach { (_, restrictions) ->
            check(restrictions.filterNot { it.isTimeRestriction }.size <= 1) { "A branch should at most have one single non-time related restriction!" }
        }
    }
}
