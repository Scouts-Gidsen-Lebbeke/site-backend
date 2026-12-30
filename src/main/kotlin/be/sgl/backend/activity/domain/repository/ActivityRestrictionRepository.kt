package be.sgl.backend.activity.domain.repository

import be.sgl.backend.activity.domain.entity.ActivityRestriction
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ActivityRestrictionRepository : JpaRepository<ActivityRestriction, Int>
