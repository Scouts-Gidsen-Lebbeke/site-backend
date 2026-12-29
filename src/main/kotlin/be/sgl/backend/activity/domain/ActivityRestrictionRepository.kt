package be.sgl.backend.activity.domain

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ActivityRestrictionRepository : JpaRepository<ActivityRestriction, Int>
