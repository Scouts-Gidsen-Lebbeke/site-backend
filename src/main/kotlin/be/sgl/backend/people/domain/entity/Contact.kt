package be.sgl.backend.people.domain.entity

import be.sgl.backend.people.ContactRole
import be.sgl.backend.people.ExternalContactData
import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.*

@Entity
class Contact : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    @ManyToOne
    lateinit var user: User
    var externalId: String? = null
    @Column(nullable = false)
    lateinit var name: String
    @Column(nullable = false)
    lateinit var firstName: String
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    lateinit var role: ContactRole
    var mobile: String? = null
    var email: String? = null
    var nis: String? = null
    @ManyToOne
    var address: Address? = null

    fun updateFrom(data: ExternalContactData, user: User) = apply {
        externalId = data.externalId
        name = data.name
        firstName = data.firstName
        this.user = user
        role = data.role
        address = user.addresses.firstOrNull { it.externalId == data.addressExternalId }
        mobile = data.mobile
        email = data.email
    }
}
