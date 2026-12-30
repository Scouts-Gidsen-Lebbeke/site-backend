package be.sgl.backend.belcotax.domain.repository

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.SubmissionStatus
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface BelcotaxSubmissionRepository : JpaRepository<BelcotaxSubmission, Int> {
    fun findByYearAndEnvironmentAndStatusIn(year: Int, environment: BelcotaxEnvironment, statuses: Collection<SubmissionStatus>): List<BelcotaxSubmission>
    fun findAllByOrderByIdDesc(): List<BelcotaxSubmission>
}
