package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDateTime
import java.util.UUID

interface ItemSplitRepository : JpaRepository<ItemSplit, UUID> {
    fun findByTabItemTabUserIdAndUpdatedAtGreaterThan(userId: UUID, date: LocalDateTime): List<ItemSplit>
    fun findByTabItemTabId(tabId: UUID): List<ItemSplit>
    fun findByTabItemIdInAndUpdatedAtGreaterThan(tabItemIds: List<UUID>, date: LocalDateTime): List<ItemSplit>
}
