package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface FriendshipRepository : JpaRepository<Friendship, UUID> {
    fun findByUserId(userId: UUID): List<Friendship>
    fun findByUserIdAndFriendName(userId: UUID, friendName: String): Friendship?
    fun countByUserId(userId: UUID): Long
    fun findByUserIdAndId(userId: UUID, id: UUID): Friendship?
}
