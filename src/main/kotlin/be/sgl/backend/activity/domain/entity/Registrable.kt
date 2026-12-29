package be.sgl.backend.activity.domain.entity

import be.sgl.backend.shared.address.Address
import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.*
import java.time.LocalDateTime

@MappedSuperclass
abstract class Registrable : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    lateinit var name: String
    @Lob
    lateinit var description: String
    var open: LocalDateTime = LocalDateTime.now()
    var closed: LocalDateTime = LocalDateTime.now()
    var start: LocalDateTime = LocalDateTime.now()
    var end: LocalDateTime = LocalDateTime.now()
    var price = 0.0
    var registrationLimit: Int? = null
    @OneToOne(cascade = [CascadeType.ALL], orphanRemoval = true)
    var address: Address? = null
    @Lob
    var additionalForm: String? = null
    var additionalFormRule: String? = null
    var cancellable: Boolean = true
    var sendConfirmation: Boolean = true
    var sendCompleteConfirmation: Boolean = false
    var communicationCC: String? = null
    var cancelled: Boolean = false
}
