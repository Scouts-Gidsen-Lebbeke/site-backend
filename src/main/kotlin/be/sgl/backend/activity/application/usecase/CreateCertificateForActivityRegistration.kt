package be.sgl.backend.activity.application.usecase

import be.sgl.backend.activity.domain.entity.ActivityRegistration
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.exception.UserNotFoundException
import be.sgl.backend.shared.util.*
import java.time.LocalDate

@Usecase
class CreateCertificateForActivityRegistration(
    private val organizationApi: OrganizationApi,
    private val userApi: UserApi
) {

    fun execute(registration: ActivityRegistration): ByteArray {
        check(registration.completed) { "A certificate can only be generated for a completed activity!" }
        val user = userApi.findSummary(registration.userId) ?: throw UserNotFoundException("#${registration.userId}")
        val owner = organizationApi.owner()
        val representative = organizationApi.representative()
        val formData = mapOf(
            "name" to user.name,
            "first_name" to user.firstName,
            "birth_date" to user.birthdate.belgian(),
            "nis_nr" to user.nis,
            "address" to user.homeAddress,
            "activity_name" to registration.subscribable.name,
            "period" to "${registration.start.belgian()} - ${registration.end.belgian()}",
            "days" to registration.calculateDays(),
            "amount" to "€ ${registration.price.pricePrecision()}",
            "payment_date" to registration.createdDate?.belgian(),
            "organization_name" to owner.name,
            "organization_address" to owner.address,
            "organization_email" to owner.email,
            "signature_date" to LocalDate.now().belgian(),
            "signatory" to representative.fullName,
            "id" to "${registration.subscribable.id}-#${registration.id}".base64Encoded()
        )
        return fillForm("forms/participation.pdf", formData, StampSpecs(representative.signature))
    }
}