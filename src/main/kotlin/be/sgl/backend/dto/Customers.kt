package be.sgl.backend.dto

import be.sgl.backend.payment.Customer
import be.sgl.backend.people.domain.User

fun customerOf(user: User) = Customer(user.getFullName(), user.email, user.customerId)
