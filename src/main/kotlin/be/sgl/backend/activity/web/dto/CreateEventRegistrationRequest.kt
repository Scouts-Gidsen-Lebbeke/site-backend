package be.sgl.backend.activity.web.dto

import be.sgl.backend.activity.domain.entity.EventRegistration
import be.sgl.backend.shared.util.PhoneNumber
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank

data class CreateEventRegistrationRequest(
    @field:NotBlank(message = "{NotBlank.event.registration.name}")
    var name: String?,
    @field:NotBlank(message = "{NotBlank.event.registration.firstName}")
    var firstName: String?,
    @field:NotBlank(message = "{NotBlank.event.registration.email}")
    @field:Email(message = "{Email.event.registration.email}")
    var email: String?,
    @field:PhoneNumber(message = "{PhoneNumber.event.registration.mobile}")
    var mobile: String?,
    var additionalData: String?
) {

    fun toEntity() = EventRegistration().also {
        it.additionalData = additionalData
        it.name = name!!
        it.firstName = firstName!!
        it.email = email!!
        it.mobile = mobile
    }
}
