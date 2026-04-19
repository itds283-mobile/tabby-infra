package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.TabGroup
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime
import java.util.UUID

@Repository
interface TabGroupRepository : JpaRepository<TabGroup, UUID> {
    fun findByOwnerIdAndId(ownerId: UUID, id: UUID): TabGroup?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from TabGroup g where g.owner.id = :ownerId and g.id = :id")
    fun findByOwnerIdAndIdForUpdate(
        @Param("ownerId") ownerId: UUID,
        @Param("id") id: UUID,
    ): TabGroup?

    fun findByOwnerIdAndUpdatedAtGreaterThan(ownerId: UUID, since: LocalDateTime): List<TabGroup>
}
