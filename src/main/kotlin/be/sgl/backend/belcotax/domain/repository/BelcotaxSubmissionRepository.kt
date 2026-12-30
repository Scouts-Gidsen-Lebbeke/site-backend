package be.sgl.backend.belcotax.domain.repository

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.SubmissionStatus
import be.sgl.backend.belcotax.domain.entity.BelcotaxSubmission
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface BelcotaxSubmissionRepository : JpaRepository<BelcotaxSubmission, Int> {
    fun existsByYearAndEnvironmentAndStatus(year: Int, environment: BelcotaxEnvironment, status: SubmissionStatus): Boolean
    fun findByYearAndEnvironmentAndStatus(year: Int, environment: BelcotaxEnvironment, status: SubmissionStatus): List<BelcotaxSubmission>
    fun findAllByOrderByIdDesc(): List<BelcotaxSubmission>
}
