package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PaymentMethodRepository : JpaRepository<PaymentMethod, UUID> {
    fun findByUserId(userId: UUID): List<PaymentMethod>
    fun findByUserIdAndId(userId: UUID, id: UUID): PaymentMethod?
    fun findByUserIdAndIsDefaultTrue(userId: UUID): List<PaymentMethod>
}
