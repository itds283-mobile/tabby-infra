package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.GroupParticipant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.LocalDateTime
import java.util.UUID

@Repository
interface GroupParticipantRepository : JpaRepository<GroupParticipant, UUID> {
    fun findByGroupOwnerIdAndUpdatedAtGreaterThan(ownerId: UUID, since: LocalDateTime): List<GroupParticipant>
    fun findByGroupIdInAndUpdatedAtGreaterThan(groupIds: List<UUID>, since: LocalDateTime): List<GroupParticipant>
}
