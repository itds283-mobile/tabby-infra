package com.chanakanlabs.tabby.entity

import jakarta.persistence.*
import org.hibernate.annotations.SQLRestriction
import java.time.LocalDateTime

@Entity
@Table(name = "tab_groups")
@SQLRestriction("deleted_at IS NULL")
class TabGroup : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    lateinit var owner: User

    @Column(nullable = false)
    lateinit var name: String

    @Column(name = "deleted_at")
    var deletedAt: LocalDateTime? = null

    @OneToMany(mappedBy = "group", cascade = [CascadeType.ALL], orphanRemoval = true)
    var tabs: MutableList<Tab> = mutableListOf()

    @OneToMany(mappedBy = "group", cascade = [CascadeType.ALL], orphanRemoval = true)
    var participants: MutableList<GroupParticipant> = mutableListOf()
}
