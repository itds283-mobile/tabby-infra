package com.chanakanlabs.tabby.entity

import jakarta.persistence.*

@Entity
@Table(name = "tab_participants")
class TabParticipant : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tab_id", nullable = false)
    lateinit var tab: Tab

    @Column(name = "user_id")
    var userId: String? = null

    @Column(nullable = false)
    lateinit var name: String

    @Column(name = "is_me", nullable = false)
    var isMe: Boolean = false

    @OneToMany(mappedBy = "participant", cascade = [CascadeType.ALL], orphanRemoval = true)
    var splits: MutableList<ItemSplit> = mutableListOf()
}
