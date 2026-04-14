package com.chanakanlabs.tabby.entity

import com.fasterxml.jackson.databind.JsonNode
import com.chanakanlabs.tabby.constant.PaymentMethodType
import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes

@Entity
@Table(name = "payment_methods")
class PaymentMethod : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    lateinit var user: User

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    lateinit var type: PaymentMethodType

    @Column(nullable = false)
    lateinit var label: String

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    var details: JsonNode? = null

    @Column(name = "is_default", nullable = false)
    var isDefault: Boolean = false
}
