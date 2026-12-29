package be.sgl.backend.organization

import java.io.File

object RepresentativeTestMother {

    fun representative() = RepresentativeBuilder()

    class RepresentativeBuilder {
        private var fullName = "Jan Peeters"
        private var title = "Vertegenwoordiger"
        private var signature = File("signature.png")

        fun fullName(fullName: String) = apply { this.fullName = fullName }

        fun title(title: String) = apply { this.title = title }

        fun signature(signature: File) = apply { this.signature = signature }

        fun build() = Representative(fullName, title, signature)
    }
}
