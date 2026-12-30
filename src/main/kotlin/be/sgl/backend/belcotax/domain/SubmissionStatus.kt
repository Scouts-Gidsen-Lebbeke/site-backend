package be.sgl.backend.belcotax.domain

enum class SubmissionStatus { AWAITING_LOGIN, SENDING, IN_PROGRESS, ACCEPTED, REJECTED, FAILED }

enum class SubmissionFailure { LOGIN_CANCELLED, LOGIN_FAILED, SENDING_FAILED, SUPERSEDED }
