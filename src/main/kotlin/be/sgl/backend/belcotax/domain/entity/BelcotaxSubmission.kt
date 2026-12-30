package be.sgl.backend.belcotax.domain.entity

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BulkProblem
import be.sgl.backend.belcotax.domain.SubmissionFailure
import be.sgl.backend.belcotax.domain.SubmissionStatus
import be.sgl.backend.shared.persistence.Auditable
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Lob
import org.hibernate.Length
import tools.jackson.databind.json.JsonMapper

@Entity
class BelcotaxSubmission() : Auditable() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Int? = null
    @Column(name = "income_year")
    var year: Int = 0
    @Enumerated(EnumType.STRING)
    lateinit var environment: BelcotaxEnvironment
    lateinit var enterpriseNumber: String
    var ficheCount: Int = 0
    @Enumerated(EnumType.STRING)
    var status: SubmissionStatus = SubmissionStatus.AWAITING_LOGIN
    @Enumerated(EnumType.STRING)
    var failure: SubmissionFailure? = null
    var bulkId: String? = null
    @Lob
    @Column(name = "problems", length = Length.LONG32)
    private var serializedProblems: String? = null

    val problems: List<BulkProblem>
        get() = serializedProblems?.let { JsonMapper().readValue(it, Array<BulkProblem>::class.java).toList() } ?: emptyList()

    constructor(year: Int, environment: BelcotaxEnvironment, enterpriseNumber: String, ficheCount: Int) : this() {
        this.year = year
        this.environment = environment
        this.enterpriseNumber = enterpriseNumber
        this.ficheCount = ficheCount
    }

    fun sending() {
        status = SubmissionStatus.SENDING
    }

    fun received(bulkId: String) {
        this.bulkId = bulkId
        status = SubmissionStatus.IN_PROGRESS
    }

    fun accepted() {
        status = SubmissionStatus.ACCEPTED
    }

    fun rejected(problems: List<BulkProblem>) {
        serializedProblems = JsonMapper().writeValueAsString(problems)
        status = SubmissionStatus.REJECTED
    }

    fun failed(failure: SubmissionFailure) {
        this.failure = failure
        status = SubmissionStatus.FAILED
    }
}
