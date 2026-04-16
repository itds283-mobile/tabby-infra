package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface FriendshipRepository : JpaRepository<Friendship, UUID> {
    fun findByUserId(userId: UUID): List<Friendship>
    fun findByUserIdAndFriendName(userId: UUID, friendName: String): Friendship?
    fun findByUserIdAndFriendEmailIgnoreCase(userId: UUID, friendEmail: String): Friendship?
    fun findByUserIdAndFriendUserId(userId: UUID, friendUserId: String): Friendship?
    fun findByFriendEmailIgnoreCase(friendEmail: String): List<Friendship>
    fun existsByUserIdAndFriendNameIgnoreCase(userId: UUID, friendName: String): Boolean
    fun existsByUserIdAndFriendEmailIgnoreCase(userId: UUID, friendEmail: String): Boolean
    fun existsByUserIdAndFriendUserId(userId: UUID, friendUserId: String): Boolean
    fun countByUserId(userId: UUID): Long
    fun findByUserIdAndId(userId: UUID, id: UUID): Friendship?
}
