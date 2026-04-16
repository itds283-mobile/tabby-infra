package com.chanakanlabs.tabby.entity

import jakarta.persistence.*

@Entity
@Table(
    name = "friendships",
    uniqueConstraints = [UniqueConstraint(columnNames = ["user_id", "friend_user_id"])]
)
class Friendship : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    lateinit var user: User

    @Column(name = "friend_user_id")
    var friendUserId: String? = null

    @Column(name = "friend_email")
    var friendEmail: String? = null

    @Column(name = "friend_name", nullable = false)
    lateinit var friendName: String
}
