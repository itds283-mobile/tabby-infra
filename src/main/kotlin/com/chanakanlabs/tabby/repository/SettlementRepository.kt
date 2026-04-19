package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDateTime
import java.util.UUID

interface SettlementRepository : JpaRepository<Settlement, UUID> {
    fun countByTabIdAndSettledAtIsNull(tabId: UUID): Long
    fun findByTabId(tabId: UUID): List<Settlement>

    @EntityGraph(attributePaths = ["tab", "fromParticipant", "toParticipant"])
    fun findByTabUserId(userId: UUID): List<Settlement>

    fun findByTabUserIdAndUpdatedAtGreaterThan(userId: UUID, date: LocalDateTime): List<Settlement>
    fun findByTabIdInAndUpdatedAtGreaterThan(tabIds: List<UUID>, date: LocalDateTime): List<Settlement>
}
