package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.dto.SyncPushRequest
import com.chanakanlabs.tabby.dto.SyncTabDto
import com.chanakanlabs.tabby.dto.SyncTabItemDto
import com.chanakanlabs.tabby.dto.SyncTabParticipantDto
import com.chanakanlabs.tabby.entity.Tab
import com.chanakanlabs.tabby.entity.TabItem
import com.chanakanlabs.tabby.entity.TabParticipant
import com.chanakanlabs.tabby.entity.User
import com.chanakanlabs.tabby.exception.BadRequestException
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.repository.GroupParticipantRepository
import com.chanakanlabs.tabby.repository.ItemSplitRepository
import com.chanakanlabs.tabby.repository.SettlementRepository
import com.chanakanlabs.tabby.repository.TabGroupRepository
import com.chanakanlabs.tabby.repository.TabItemRepository
import com.chanakanlabs.tabby.repository.TabParticipantRepository
import com.chanakanlabs.tabby.repository.TabRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

/**
 * Regression tests that lock in the `/sync/push` architectural invariants:
 *
 *  1. Finalized/settled tabs are server-authoritative — sync cannot mutate them
 *     nor any of their items/participants/splits.
 *  2. `tab.status` is server-authoritative — clients cannot transition a tab to
 *     FINALIZED or SETTLED by smuggling the status through a sync payload.
 *  3. Money fields on the wire are strings. Malformed values must produce a 400
 *     (BadRequestException), never an uncaught NumberFormatException → 500.
 *
 * If you are tempted to loosen these, re-read AGENTS.md first.
 */
class SyncServiceTest {

    private val tabRepository = mockk<TabRepository>(relaxed = true)
    private val tabItemRepository = mockk<TabItemRepository>(relaxed = true)
    private val tabParticipantRepository = mockk<TabParticipantRepository>(relaxed = true)
    private val itemSplitRepository = mockk<ItemSplitRepository>(relaxed = true)
    private val settlementRepository = mockk<SettlementRepository>(relaxed = true)
    private val tabGroupRepository = mockk<TabGroupRepository>(relaxed = true)
    private val groupParticipantRepository = mockk<GroupParticipantRepository>(relaxed = true)

    private val service = SyncService(
        tabRepository = tabRepository,
        tabItemRepository = tabItemRepository,
        tabParticipantRepository = tabParticipantRepository,
        itemSplitRepository = itemSplitRepository,
        settlementRepository = settlementRepository,
        tabGroupRepository = tabGroupRepository,
        groupParticipantRepository = groupParticipantRepository,
    )

    private val userId = UUID.randomUUID()

    private fun tabEntity(id: UUID, status: TabStatus): Tab {
        val owner = User().apply { this.id = userId }
        return Tab().apply {
            this.id = id
            this.user = owner
            this.merchantName = "Original"
            this.status = status
            this.updatedAt = LocalDateTime.of(2026, 1, 1, 0, 0)
        }
    }

    private fun tabDto(
        id: UUID,
        status: TabStatus = TabStatus.ACTIVE,
        totalBill: String = "100.00",
        merchantName: String = "Injected",
        updatedAt: OffsetDateTime = OffsetDateTime.now(ZoneOffset.UTC),
    ): SyncTabDto {
        return SyncTabDto(
            id = id.toString(),
            updatedAt = updatedAt.toString(),
            merchantName = merchantName,
            date = updatedAt.toString(),
            totalBill = totalBill,
            status = status,
        )
    }

    @Test
    fun `push rejects mutations to a finalized tab`() {
        val tabId = UUID.randomUUID()
        every { tabRepository.findById(tabId) } returns Optional.of(tabEntity(tabId, TabStatus.FINALIZED))

        val payload = SyncPushRequest(tabs = listOf(tabDto(tabId)))

        assertThrows(ForbiddenException::class.java) {
            service.push(userId.toString(), payload)
        }
    }

    @Test
    fun `push rejects mutations to a settled tab`() {
        val tabId = UUID.randomUUID()
        every { tabRepository.findById(tabId) } returns Optional.of(tabEntity(tabId, TabStatus.SETTLED))

        val payload = SyncPushRequest(tabs = listOf(tabDto(tabId)))

        assertThrows(ForbiddenException::class.java) {
            service.push(userId.toString(), payload)
        }
    }

    @Test
    fun `push rejects item changes on a finalized tab`() {
        val tabId = UUID.randomUUID()
        val itemId = UUID.randomUUID()
        val finalizedTab = tabEntity(tabId, TabStatus.FINALIZED)
        val existingItem = TabItem().apply {
            this.id = itemId
            this.tab = finalizedTab
            this.name = "Item"
            this.price = java.math.BigDecimal("10.00")
            this.quantity = 1
        }
        every { tabItemRepository.findById(itemId) } returns Optional.of(existingItem)

        val payload = SyncPushRequest(
            tabItems = listOf(
                SyncTabItemDto(id = itemId.toString(), tabId = tabId.toString(), name = "x", price = "5", quantity = 1),
            ),
        )

        assertThrows(ForbiddenException::class.java) {
            service.push(userId.toString(), payload)
        }
    }

    @Test
    fun `push rejects participant changes on a finalized tab`() {
        val tabId = UUID.randomUUID()
        val partId = UUID.randomUUID()
        val finalizedTab = tabEntity(tabId, TabStatus.FINALIZED)
        val existingParticipant = TabParticipant().apply {
            this.id = partId
            this.tab = finalizedTab
            this.name = "P"
        }
        every { tabParticipantRepository.findById(partId) } returns Optional.of(existingParticipant)

        val payload = SyncPushRequest(
            tabParticipants = listOf(
                SyncTabParticipantDto(id = partId.toString(), tabId = tabId.toString(), name = "renamed", me = false),
            ),
        )

        assertThrows(ForbiddenException::class.java) {
            service.push(userId.toString(), payload)
        }
    }

    @Test
    fun `push forces new tabs to ACTIVE regardless of client-supplied status`() {
        val tabId = UUID.randomUUID()
        every { tabRepository.findById(tabId) } returns Optional.empty()

        val saved = slot<Tab>()
        every { tabRepository.save(capture(saved)) } answers { saved.captured }

        val payload = SyncPushRequest(
            tabs = listOf(tabDto(tabId, status = TabStatus.SETTLED)),
        )

        service.push(userId.toString(), payload)

        assertEquals(TabStatus.ACTIVE, saved.captured.status)
    }

    @Test
    fun `push never overwrites status of an existing tab`() {
        val tabId = UUID.randomUUID()
        val existing = tabEntity(tabId, TabStatus.ACTIVE)
        every { tabRepository.findById(tabId) } returns Optional.of(existing)

        service.push(
            userId.toString(),
            SyncPushRequest(
                tabs = listOf(tabDto(tabId, status = TabStatus.FINALIZED, merchantName = "new")),
            ),
        )

        assertEquals(TabStatus.ACTIVE, existing.status)
    }

    @Test
    fun `push returns 400 (not 500) for malformed BigDecimal strings`() {
        val tabId = UUID.randomUUID()
        every { tabRepository.findById(tabId) } returns Optional.empty()

        val payload = SyncPushRequest(
            tabs = listOf(tabDto(tabId, totalBill = "not-a-number")),
        )

        assertThrows(BadRequestException::class.java) {
            service.push(userId.toString(), payload)
        }

        // Never persists a tab with garbage data.
        verify(exactly = 0) { tabRepository.save(any()) }
    }

    @Test
    fun `push rejects client-fabricated settlements`() {
        val tabId = UUID.randomUUID()
        val settlementId = UUID.randomUUID()
        every { tabRepository.findById(tabId) } returns Optional.empty()
        every { settlementRepository.findById(settlementId) } returns Optional.empty()

        val payload = SyncPushRequest(
            settlements = listOf(
                com.chanakanlabs.tabby.dto.SyncSettlementDto(
                    id = settlementId.toString(),
                    tabId = tabId.toString(),
                    fromParticipantId = UUID.randomUUID().toString(),
                    toParticipantId = UUID.randomUUID().toString(),
                    amount = "10.00",
                ),
            ),
        )

        assertThrows(ForbiddenException::class.java) {
            service.push(userId.toString(), payload)
        }
    }
}
