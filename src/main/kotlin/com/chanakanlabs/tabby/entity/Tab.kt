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

    @Column(name = "merchant_name", nullable = false)
    lateinit var merchantName: String

    @Column(nullable = false)
    var date: LocalDateTime = LocalDateTime.now()

    @Column(name = "total_bill", precision = 12, scale = 2)
    var totalBill: BigDecimal = BigDecimal.ZERO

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
