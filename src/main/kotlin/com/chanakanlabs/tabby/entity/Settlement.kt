package com.chanakanlabs.tabby.entity

import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity
@Table(name = "settlements")
class Settlement : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tab_id", nullable = false)
    lateinit var tab: Tab

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_participant_id", nullable = false)
    lateinit var fromParticipant: TabParticipant

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_participant_id", nullable = false)
    lateinit var toParticipant: TabParticipant

    @Column(precision = 12, scale = 2, nullable = false)
    var amount: BigDecimal = BigDecimal.ZERO

    @Column(name = "settled_at")
    var settledAt: LocalDateTime? = null
}
