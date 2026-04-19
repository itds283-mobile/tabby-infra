package com.chanakanlabs.tabby.entity

import jakarta.persistence.*

@Entity
@Table(name = "group_participants")
class GroupParticipant : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", nullable = false)
    lateinit var group: TabGroup

    @Column(name = "user_id")
    var userId: String? = null

    @Column(nullable = false)
    lateinit var name: String

    @Column(name = "is_me", nullable = false)
    var isMe: Boolean = false
}
