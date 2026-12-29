package be.sgl.backend.organization

object BranchDTOTestMother {

    fun branchDto() = BranchDTOBuilder()

    class BranchDTOBuilder {
        private var id = 1

        fun id(id: Int) = apply { this.id = id }

        fun build() = BranchDTO(id, "branchName", "image.png", "branch@corp.com", 6, 8, null, null, null,
            BranchStatus.ACTIVE, null)
    }
}
