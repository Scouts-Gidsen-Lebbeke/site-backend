package be.sgl.backend.belcotax.domain.entity

import be.sgl.backend.belcotax.domain.BelcotaxEnvironment
import be.sgl.backend.belcotax.domain.BelcotaxEnvironment.ACCEPTANCE

object BelcotaxSubmissionTestMother {

    fun submission() = BelcotaxSubmissionBuilder()

    class BelcotaxSubmissionBuilder {
        private var id: Int? = 1
        private var environment = ACCEPTANCE
        private var bulkId: String? = null

        fun id(id: Int?) = apply { this.id = id }

        fun environment(environment: BelcotaxEnvironment) = apply { this.environment = environment }

        fun received(bulkId: String) = apply { this.bulkId = bulkId }

        fun build() = BelcotaxSubmission(2026, environment, "0800342347", 2).also { submission ->
            submission.id = id
            bulkId?.let(submission::received)
        }
    }
}
