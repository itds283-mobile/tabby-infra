package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDateTime
import java.util.UUID

interface TabItemRepository : JpaRepository<TabItem, UUID> {
    fun findByTabUserIdAndUpdatedAtGreaterThan(userId: UUID, date: LocalDateTime): List<TabItem>
    fun findByTabIdInAndUpdatedAtGreaterThan(tabIds: List<UUID>, date: LocalDateTime): List<TabItem>
}
