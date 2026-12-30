package be.sgl.backend.organization.application

import be.sgl.backend.organization.domain.repository.OrganizationRepository
import be.sgl.backend.organization.web.dto.OrganizationDTO
import be.sgl.backend.shared.address.AddressRepository
import be.sgl.backend.shared.exception.OrganizationNotFoundException
import be.sgl.backend.shared.image.ImageService
import be.sgl.backend.shared.image.ImageService.ImageDirectory.ORGANIZATION
import be.sgl.backend.shared.image.ImageService.ImageDirectory.TEMPORARY
import be.sgl.backend.shared.util.nullIfBlank
import mu.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class OrganizationService(
    private val organizationRepository: OrganizationRepository,
    private val organizationProvider: OrganizationProvider,
    private val addressRepository: AddressRepository,
    private val imageService: ImageService
) {

    private val logger = KotlinLogging.logger {}

    fun getOwner(): OrganizationDTO {
        return OrganizationDTO.of(organizationProvider.getOwner())
    }

    fun getCertifier(): OrganizationDTO {
        return OrganizationDTO.of(organizationProvider.getCertifier())
    }

    @Transactional(rollbackFor = [Exception::class])
    fun createOrganization(dto: OrganizationDTO): OrganizationDTO {
        val organization = dto.toEntity()
        check(organizationRepository.getByType(dto.type) == null) { "This organization already exists!" }
        organization.image = organization.image.nullIfBlank()
        organization.address = addressRepository.save(organization.address)
        val saved = organizationRepository.saveAndFlush(organization)
        saved.image?.let { imageService.move(it, TEMPORARY, ORGANIZATION) }
        return OrganizationDTO.of(saved)
    }

    @Transactional(rollbackFor = [Exception::class])
    fun updateOrganization(id: Int, dto: OrganizationDTO): OrganizationDTO {
        val organization = organizationRepository.findById(id).orElseThrow { OrganizationNotFoundException() }
        val oldAddress = organization.address
        val oldImage = organization.image
        val newImage = dto.image.nullIfBlank()
        organization.name = dto.name
        organization.kbo = dto.kbo
        if (dto.address.id == null) {
            organization.address = addressRepository.save(dto.address.toEntity())
            addressRepository.delete(oldAddress)
        }
        organization.image = newImage
        organization.description = dto.description
        organization.contactMethods.clear()
        organization.contactMethods.addAll(dto.contactMethods.map { it.toEntity(organization) })
        val saved = organizationRepository.saveAndFlush(organization)
        if (oldImage != newImage) {
            newImage?.let { imageService.move(it, TEMPORARY, ORGANIZATION) }
            oldImage?.let(::deleteImage)
        }
        return OrganizationDTO.of(saved)
    }

    private fun deleteImage(image: String) {
        runCatching { imageService.delete(ORGANIZATION, image) }
            .onFailure { logger.warn { "Old organization image $image could not be deleted: ${it.message}" } }
    }
}