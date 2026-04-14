package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import com.chanakanlabs.tabby.constant.*
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDateTime
import java.util.UUID

interface TabRepository : JpaRepository<Tab, UUID> {
    fun findByUserId(userId: UUID): List<Tab>
    fun countByUserId(userId: UUID): Long
    fun findByUserIdAndStatus(userId: UUID, status: TabStatus): List<Tab>
    fun findByUserIdAndId(userId: UUID, id: UUID): Tab?
    fun findByUserIdAndUpdatedAtGreaterThan(userId: UUID, date: LocalDateTime): List<Tab>
}
