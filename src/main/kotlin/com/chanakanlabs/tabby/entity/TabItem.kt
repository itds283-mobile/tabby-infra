package com.chanakanlabs.tabby.entity

import jakarta.persistence.*
import java.math.BigDecimal

@Entity
@Table(name = "tab_items")
class TabItem : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tab_id", nullable = false)
    lateinit var tab: Tab

    @Column(nullable = false)
    lateinit var name: String

    @Column(precision = 12, scale = 2, nullable = false)
    var price: BigDecimal = BigDecimal.ZERO

    @Column(nullable = false)
    var quantity: Int = 1

    @OneToMany(mappedBy = "tabItem", cascade = [CascadeType.ALL], orphanRemoval = true)
    var splits: MutableList<ItemSplit> = mutableListOf()
}
