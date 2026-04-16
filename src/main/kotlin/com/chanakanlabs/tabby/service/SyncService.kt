package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.*
import com.chanakanlabs.tabby.entity.*
import com.chanakanlabs.tabby.constant.*
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.repository.*
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Service
class SyncService(
    private val tabRepository: TabRepository,
    private val tabItemRepository: TabItemRepository,
    private val tabParticipantRepository: TabParticipantRepository,
    private val itemSplitRepository: ItemSplitRepository,
    private val settlementRepository: SettlementRepository
) {
    private val logger = LoggerFactory.getLogger(SyncService::class.java)

    @Transactional
    fun push(userId: String, payload: SyncPushRequest): SyncPushResponse {
        logger.info("Sync push from user {}: {} tabs", userId, payload.tabs.size)
        val userUuid = UUID.fromString(userId)

        // Upsert tabs
        payload.tabs.forEach { tabData ->
            val tabUuid = UUID.fromString(tabData.id)
            val existingTab = tabRepository.findById(tabUuid).orElse(null)
            
            if (existingTab != null) {
                if (existingTab.user.id != userUuid) throw ForbiddenException("Unauthorized tab access")
                val requestUpdated = OffsetDateTime.parse(tabData.updatedAt).toLocalDateTime()
                if (requestUpdated.isAfter(existingTab.updatedAt ?: LocalDateTime.MIN)) {
                    existingTab.merchantName = tabData.merchantName
                    existingTab.date = OffsetDateTime.parse(tabData.date).toLocalDateTime()
                    existingTab.totalBill = BigDecimal(tabData.totalBill)
                    existingTab.taxAmount = parseDecimal(tabData.taxAmount)
                    existingTab.vatInclusive = tabData.vatInclusive
                    existingTab.serviceChargeAmount = parseDecimal(tabData.serviceChargeAmount)
                    existingTab.discountAmount = parseDecimal(tabData.discountAmount)
                    existingTab.status = tabData.status
                    existingTab.deletedAt = tabData.deletedAt?.let { OffsetDateTime.parse(it).toLocalDateTime() }
                    tabRepository.save(existingTab)
                }
            } else {
                val tab = Tab().apply {
                    id = tabUuid
                    user = User().apply { id = userUuid }
                    merchantName = tabData.merchantName
                    date = OffsetDateTime.parse(tabData.date).toLocalDateTime()
                    totalBill = BigDecimal(tabData.totalBill)
                    taxAmount = parseDecimal(tabData.taxAmount)
                    vatInclusive = tabData.vatInclusive
                    serviceChargeAmount = parseDecimal(tabData.serviceChargeAmount)
                    discountAmount = parseDecimal(tabData.discountAmount)
                    status = tabData.status
                }
                tabRepository.save(tab)
            }
        }

        // Upsert items
        payload.tabItems.forEach { itemData ->
            val itemUuid = UUID.fromString(itemData.id)
            val tabUuid = UUID.fromString(itemData.tabId)
            val existingItem = tabItemRepository.findById(itemUuid).orElse(null)

            if (existingItem != null) {
                val tab = existingItem.tab
                if (tab.user.id != userUuid) throw ForbiddenException("Unauthorized item access")
                existingItem.name = itemData.name
                existingItem.price = BigDecimal(itemData.price)
                existingItem.quantity = itemData.quantity
                tabItemRepository.save(existingItem)
            } else {
                val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
                    ?: throw ForbiddenException("Unauthorized tab access for item")
                
                val item = TabItem().apply {
                    id = itemUuid
                    this.tab = tab
                    name = itemData.name
                    price = BigDecimal(itemData.price)
                    quantity = itemData.quantity
                }
                tabItemRepository.save(item)
            }
        }

        // Upsert participants
        payload.tabParticipants.forEach { partData ->
            val partUuid = UUID.fromString(partData.id)
            val tabUuid = UUID.fromString(partData.tabId)
            val existingPart = tabParticipantRepository.findById(partUuid).orElse(null)

            if (existingPart != null) {
                if (existingPart.tab.user.id != userUuid) throw ForbiddenException("Unauthorized participant access")
                existingPart.name = partData.name
                existingPart.isMe = partData.isMe
                tabParticipantRepository.save(existingPart)
            } else {
                val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
                    ?: throw ForbiddenException("Unauthorized tab access for participant")
                
                val part = TabParticipant().apply {
                    id = partUuid
                    this.tab = tab
                    name = partData.name
                    isMe = partData.isMe
                    this.userId = partData.userId
                }
                tabParticipantRepository.save(part)
            }
        }

        // Upsert splits
        payload.itemSplits.forEach { splitData ->
            val splitUuid = UUID.fromString(splitData.id)
            val tabItemUuid = UUID.fromString(splitData.tabItemId)
            val partUuid = UUID.fromString(splitData.participantId)
            val existingSplit = itemSplitRepository.findById(splitUuid).orElse(null)

            if (existingSplit != null) {
                if (existingSplit.tabItem.tab.user.id != userUuid) throw ForbiddenException("Unauthorized split access")
                if (existingSplit.tabItem.tab.status == TabStatus.SETTLED || existingSplit.tabItem.tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot modify item splits of a finalized/settled tab.")
                }
                existingSplit.amount = BigDecimal(splitData.amount)
                itemSplitRepository.save(existingSplit)
            } else {
                val tabItem = tabItemRepository.findById(tabItemUuid).orElseThrow { ForbiddenException("Unauthorized item access for split") }
                if (tabItem.tab.user.id != userUuid) throw ForbiddenException("Unauthorized item access for split")
                if (tabItem.tab.status == TabStatus.SETTLED || tabItem.tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot add splits to a finalized/settled tab.")
                }
                
                val participant = tabParticipantRepository.findById(partUuid).orElseThrow { ForbiddenException("Unauthorized participant access for split") }
                
                val split = ItemSplit().apply {
                    id = splitUuid
                    this.tabItem = tabItem
                    this.participant = participant
                    amount = BigDecimal(splitData.amount)
                }
                itemSplitRepository.save(split)
            }
        }

        // Upsert settlements
        payload.settlements.forEach { settData ->
            val settUuid = UUID.fromString(settData.id)
            val tabUuid = UUID.fromString(settData.tabId)
            val existingSett = settlementRepository.findById(settUuid).orElse(null)

            if (existingSett != null) {
                if (existingSett.tab.user.id != userUuid) throw ForbiddenException("Unauthorized settlement access")
                // ARCHITECTURE RULE: Prevent client from modifying settledAt status or amounts via sync. 
                // Any attempt to change these fields from what the server expects is an error.
                if (settData.settledAt != null && existingSett.settledAt == null) {
                    throw ForbiddenException("Settlement status cannot be changed via Sync. Use payment endpoints.")
                }
            } else {
                // ARCHITECTURE RULE: Only the server can mathematically generate settlements during Finalization.
                // Do not allow client devices to push newly fabricated settlement objects.
                throw ForbiddenException("Settlements cannot be created via Sync. Finalize the tab via /split or /finalize.")
            }
        }

        return SyncPushResponse(success = true, syncedAt = Instant.now().toString())
    }

    @Transactional(readOnly = true)
    fun pull(userId: String, lastSyncTimestamp: String?): SyncPullResponse {
        val userUuid = UUID.fromString(userId)
        val since = lastSyncTimestamp?.takeIf { it.isNotBlank() }?.let { OffsetDateTime.parse(it).toLocalDateTime() } ?: LocalDateTime.MIN

        val tabs = tabRepository.findByUserIdAndUpdatedAtGreaterThan(userUuid, since)
        val tabIds = tabs.map { it.id!! }

        val tabItems = if (tabIds.isNotEmpty()) tabItemRepository.findByTabIdInAndUpdatedAtGreaterThan(tabIds, since) else emptyList()
        val tabParticipants = if (tabIds.isNotEmpty()) tabParticipantRepository.findByTabIdInAndUpdatedAtGreaterThan(tabIds, since) else emptyList()
        
        val tabItemIds = tabItems.map { it.id!! }
        val itemSplits = if (tabItemIds.isNotEmpty()) itemSplitRepository.findByTabItemIdInAndUpdatedAtGreaterThan(tabItemIds, since) else emptyList()
        
        val settlements = if (tabIds.isNotEmpty()) settlementRepository.findByTabIdInAndUpdatedAtGreaterThan(tabIds, since) else emptyList()

        return SyncPullResponse(
            tabs = tabs.map { 
                SyncTabDto(
                    id = it.id.toString(),
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: "",
                    merchantName = it.merchantName,
                    date = it.date.atOffset(ZoneOffset.UTC).toString(),
                    totalBill = it.totalBill.toPlainString(),
                    taxAmount = it.taxAmount.toPlainString(),
                    vatInclusive = it.vatInclusive,
                    serviceChargeAmount = it.serviceChargeAmount.toPlainString(),
                    discountAmount = it.discountAmount.toPlainString(),
                    status = it.status,
                    deletedAt = it.deletedAt?.atOffset(ZoneOffset.UTC)?.toString(),
                    createdAt = it.createdAt?.atOffset(ZoneOffset.UTC)?.toString()
                )
            },
            tabItems = tabItems.map { 
                SyncTabItemDto(
                    id = it.id.toString(),
                    tabId = it.tab.id.toString(),
                    name = it.name,
                    price = it.price.toPlainString(),
                    quantity = it.quantity,
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: ""
                )
            },
            tabParticipants = tabParticipants.map { 
                SyncTabParticipantDto(
                    id = it.id.toString(),
                    tabId = it.tab.id.toString(),
                    name = it.name,
                    isMe = it.isMe,
                    userId = it.userId,
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: ""
                )
            },
            itemSplits = itemSplits.map { 
                SyncItemSplitDto(
                    id = it.id.toString(),
                    tabItemId = it.tabItem.id.toString(),
                    participantId = it.participant.id.toString(),
                    amount = it.amount.toPlainString(),
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: ""
                )
            },
            settlements = settlements.map { 
                SyncSettlementDto(
                    id = it.id.toString(),
                    tabId = it.tab.id.toString(),
                    fromParticipantId = it.fromParticipant.id.toString(),
                    toParticipantId = it.toParticipant.id.toString(),
                    amount = it.amount.toPlainString(),
                    settledAt = it.settledAt?.atOffset(ZoneOffset.UTC)?.toString(),
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: ""
                )
            },
            syncedAt = Instant.now().toString()
        )
    }

    private fun parseDecimal(value: String?): BigDecimal {
        return value?.trim()?.takeIf { it.isNotEmpty() }?.let { BigDecimal(it) } ?: BigDecimal.ZERO
    }
}
