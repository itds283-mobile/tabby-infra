package com.chanakanlabs.tabby.entity

import jakarta.persistence.*
import java.math.BigDecimal

@Entity
@Table(name = "item_splits")
class ItemSplit : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tab_item_id", nullable = false)
    lateinit var tabItem: TabItem

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id", nullable = false)
    lateinit var participant: TabParticipant

    @Column(precision = 12, scale = 2, nullable = false)
    var amount: BigDecimal = BigDecimal.ZERO
}
