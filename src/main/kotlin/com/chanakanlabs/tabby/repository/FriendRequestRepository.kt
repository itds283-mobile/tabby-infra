package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.FriendRequest
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface FriendRequestRepository : JpaRepository<FriendRequest, UUID> {
    fun findByRequesteeIdOrderByCreatedAtDesc(requesteeId: UUID): List<FriendRequest>
    fun findByRequesterIdOrderByCreatedAtDesc(requesterId: UUID): List<FriendRequest>
    fun findByIdAndRequesteeId(id: UUID, requesteeId: UUID): FriendRequest?
    fun findByIdAndRequesterId(id: UUID, requesterId: UUID): FriendRequest?
    fun findByRequesterIdAndRequesteeId(requesterId: UUID, requesteeId: UUID): FriendRequest?
    fun existsByRequesterIdAndRequesteeId(requesterId: UUID, requesteeId: UUID): Boolean
}