package be.sgl.backend.groepsadmin.application.usecase

import be.sgl.backend.groepsadmin.application.ExternalUsecase
import be.sgl.backend.groepsadmin.application.toContactData
import be.sgl.backend.groepsadmin.application.toExternalAddress
import be.sgl.backend.groepsadmin.client.api.LedenApi
import be.sgl.backend.people.ExternalUserUpdate
import be.sgl.backend.people.UserApi
import be.sgl.backend.people.UserProfile

@ExternalUsecase
class FetchExternalData(
    private val userApi: UserApi,
    private val ledenApi: LedenApi
) {

    fun execute(profile: UserProfile) {
        val lid = ledenApi.getLid(profile.externalId ?: return)
        userApi.applyExternalData(profile.id, ExternalUserUpdate(
            mobile = lid.persoonsgegevens.gsm,
            accountNo = lid.persoonsgegevens.rekeningnummer,
            memberId = lid.verbondsgegevens?.lidnummer,
            addresses = lid.adressen.map { it.toExternalAddress(it.bus?.takeIf(String::isNotBlank)) },
            contacts = lid.contacten.map { it.toContactData() }
        ))
    }
}
