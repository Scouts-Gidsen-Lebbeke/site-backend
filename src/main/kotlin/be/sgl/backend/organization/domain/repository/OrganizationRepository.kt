package be.sgl.backend.organization.domain.repository

import be.sgl.backend.organization.domain.OrganizationType
import be.sgl.backend.organization.domain.entity.Organization
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface OrganizationRepository : JpaRepository<Organization, Int> {
    fun getByType(type: OrganizationType): Organization?
}