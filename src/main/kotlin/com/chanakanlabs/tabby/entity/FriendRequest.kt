package com.chanakanlabs.tabby.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity
@Table(
    name = "friend_requests",
    uniqueConstraints = [UniqueConstraint(columnNames = ["requester_user_id", "requestee_user_id"])]
)
class FriendRequest : BaseEntity() {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requester_user_id", nullable = false)
    lateinit var requester: User

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requestee_user_id", nullable = false)
    lateinit var requestee: User

    @Column(name = "request_message")
    var requestMessage: String? = null
}