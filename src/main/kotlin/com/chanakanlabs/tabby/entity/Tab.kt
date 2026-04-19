package com.chanakanlabs.tabby.entity

import com.chanakanlabs.tabby.constant.TabStatus
import jakarta.persistence.*
import org.hibernate.annotations.SQLRestriction
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity
@Table(name = "tabs")
@SQLRestriction("deleted_at IS NULL")
class Tab : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    lateinit var user: User

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    var group: TabGroup? = null

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payer_id")
    var payer: TabParticipant? = null

    @Column(name = "merchant_name", nullable = false)
    lateinit var merchantName: String

    @Column(nullable = false)
    var date: LocalDateTime = LocalDateTime.now()

    @Column(name = "total_bill", precision = 12, scale = 2)
    var totalBill: BigDecimal = BigDecimal.ZERO

    @Column(name = "tax_amount", precision = 12, scale = 2)
    var taxAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "service_charge_amount", precision = 12, scale = 2)
    var serviceChargeAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "discount_amount", precision = 12, scale = 2)
    var discountAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "vat_inclusive", nullable = false)
    var vatInclusive: Boolean = true

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: TabStatus = TabStatus.ACTIVE

    @Column(name = "receipt_image_url")
    var receiptImageUrl: String? = null

    @Column(name = "deleted_at")
    var deletedAt: LocalDateTime? = null

    @OneToMany(mappedBy = "tab", cascade = [CascadeType.ALL], orphanRemoval = true)
    var items: MutableList<TabItem> = mutableListOf()

    @OneToMany(mappedBy = "tab", cascade = [CascadeType.ALL], orphanRemoval = true)
    var participants: MutableList<TabParticipant> = mutableListOf()

    @OneToMany(mappedBy = "tab", cascade = [CascadeType.ALL], orphanRemoval = true)
    var settlements: MutableList<Settlement> = mutableListOf()
}
