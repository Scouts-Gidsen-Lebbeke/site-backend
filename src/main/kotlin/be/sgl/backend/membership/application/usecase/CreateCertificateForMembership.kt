package be.sgl.backend.membership.application.usecase

import be.sgl.backend.membership.domain.entity.Membership
import be.sgl.backend.organization.OrganizationApi
import be.sgl.backend.people.UserApi
import be.sgl.backend.shared.util.*
import java.time.LocalDate

@Usecase
class CreateCertificateForMembership(
    private val organizationApi: OrganizationApi,
    private val userApi: UserApi
) {

    fun execute(membership: Membership): ByteArray {
        check(membership.paid) { "A certificate can only be generated for a paid membership!" }
        val member = checkNotNull(userApi.findSummary(membership.userId)) { "User #${membership.userId} of membership #${membership.id} not found!" }
        val owner = organizationApi.owner()
        val representative = organizationApi.representative()
        val formData = mapOf(
            "name" to member.name,
            "first_name" to member.firstName,
            "birth_date" to member.birthdate.belgian(),
            "nis_nr" to member.nis,
            "address" to member.homeAddress,
            "membership_period" to membership.period,
            "amount" to "€ ${membership.price.pricePrecision()}",
            "payment_date" to membership.createdDate?.belgian(),
            "organization_name" to owner.name,
            "organization_address" to owner.address,
            "organization_email" to owner.email,
            "signature_date" to LocalDate.now().belgian(),
            "signatory" to representative.fullName,
            "id" to "${membership.period.id}-#${membership.id}".base64Encoded()
        )
        return fillForm("forms/membership.pdf", formData, StampSpecs(representative.signature))
    }
}
