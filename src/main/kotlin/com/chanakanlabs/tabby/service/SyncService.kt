package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.*
import com.chanakanlabs.tabby.entity.*
import com.chanakanlabs.tabby.constant.*
import com.chanakanlabs.tabby.exception.BadRequestException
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
    private val settlementRepository: SettlementRepository,
    private val tabGroupRepository: TabGroupRepository,
    private val groupParticipantRepository: GroupParticipantRepository,
) {
    private val logger = LoggerFactory.getLogger(SyncService::class.java)

    @Transactional
    fun push(userId: String, payload: SyncPushRequest): SyncPushResponse {
        logger.info("Sync push from user {}: {} tabs, {} groups", userId, payload.tabs.size, payload.groups.size)
        val userUuid = UUID.fromString(userId)
        val groupsById = mutableMapOf<UUID, TabGroup>()
        val tabsById = mutableMapOf<UUID, Tab>()

        // Upsert groups
        payload.groups.forEach { groupData ->
            val groupUuid = UUID.fromString(groupData.id)
            val existingGroup = tabGroupRepository.findByOwnerIdAndIdForUpdate(userUuid, groupUuid)
            
            if (existingGroup != null) {
                val requestUpdated = OffsetDateTime.parse(groupData.updatedAt).toLocalDateTime()
                if (requestUpdated.isAfter(existingGroup.updatedAt ?: LocalDateTime.MIN)) {
                    existingGroup.name = groupData.name
                    existingGroup.deletedAt = groupData.deletedAt?.let { OffsetDateTime.parse(it).toLocalDateTime() }
                }
                groupsById[groupUuid] = existingGroup
            } else {
                val group = TabGroup().apply {
                    id = groupUuid
                    owner = User().apply { id = userUuid }
                    name = groupData.name
                    deletedAt = groupData.deletedAt?.let { OffsetDateTime.parse(it).toLocalDateTime() }
                }
                groupsById[groupUuid] = tabGroupRepository.save(group)
            }
        }

        // Flush group changes before child writes to reduce cross-entity flush races.
        tabGroupRepository.flush()

        // Upsert group participants
        payload.groupParticipants.forEach { partData ->
            val partUuid = UUID.fromString(partData.id)
            val groupUuid = UUID.fromString(partData.groupId)
            val existingPart = groupParticipantRepository.findById(partUuid).orElse(null)

            if (existingPart != null) {
                if (existingPart.group.owner.id != userUuid) throw ForbiddenException("Unauthorized group participant access")
                existingPart.name = partData.name
                existingPart.isMe = partData.me
            } else {
                val group = groupsById[groupUuid]
                    ?: tabGroupRepository.findByOwnerIdAndIdForUpdate(userUuid, groupUuid)
                        ?.also { groupsById[groupUuid] = it }
                    ?: throw ForbiddenException("Unauthorized group access for participant")
                
                val part = GroupParticipant().apply {
                    id = partUuid
                    this.group = group
                    name = partData.name
                    isMe = partData.me
                    this.userId = partData.userId
                }
                groupParticipantRepository.save(part)
            }
        }

        // Upsert tabs
        payload.tabs.forEach { tabData ->
            val tabUuid = UUID.fromString(tabData.id)
            val existingTab = tabRepository.findById(tabUuid).orElse(null)
            val group = tabData.groupId
                ?.takeIf { it.isNotBlank() }
                ?.let { groupId ->
                    val groupUuid = UUID.fromString(groupId)
                    groupsById[groupUuid]
                        ?: tabGroupRepository.findByOwnerIdAndIdForUpdate(userUuid, groupUuid)
                            ?.also { groupsById[groupUuid] = it }
                        ?: throw ForbiddenException("Unauthorized group access for tab")
                }

            if (existingTab != null) {
                if (existingTab.user.id != userUuid) throw ForbiddenException("Unauthorized tab access")
                // Architecture rule: finalized/settled tabs are server-authoritative; sync cannot mutate them.
                if (existingTab.status == TabStatus.SETTLED || existingTab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot modify a finalized or settled tab via sync.")
                }
                val requestUpdated = OffsetDateTime.parse(tabData.updatedAt).toLocalDateTime()
                if (requestUpdated.isAfter(existingTab.updatedAt ?: LocalDateTime.MIN)) {
                    existingTab.merchantName = tabData.merchantName
                    existingTab.date = OffsetDateTime.parse(tabData.date).toLocalDateTime()
                    existingTab.totalBill = parseRequiredDecimal(tabData.totalBill, "tab.totalBill")
                    existingTab.taxAmount = parseDecimal(tabData.taxAmount)
                    existingTab.vatInclusive = tabData.vatInclusive
                    existingTab.serviceChargeAmount = parseDecimal(tabData.serviceChargeAmount)
                    existingTab.discountAmount = parseDecimal(tabData.discountAmount)
                    // tabData.status is intentionally ignored: status transitions (ACTIVE→FINALIZED→SETTLED)
                    // are server-authoritative and happen via /split, /finalize, and payment endpoints.
                    existingTab.deletedAt = tabData.deletedAt?.let { OffsetDateTime.parse(it).toLocalDateTime() }
                    existingTab.group = group
                }
                tabsById[tabUuid] = existingTab
            } else {
                val tab = Tab().apply {
                    id = tabUuid
                    user = User().apply { id = userUuid }
                    merchantName = tabData.merchantName
                    date = OffsetDateTime.parse(tabData.date).toLocalDateTime()
                    totalBill = parseRequiredDecimal(tabData.totalBill, "tab.totalBill")
                    taxAmount = parseDecimal(tabData.taxAmount)
                    vatInclusive = tabData.vatInclusive
                    serviceChargeAmount = parseDecimal(tabData.serviceChargeAmount)
                    discountAmount = parseDecimal(tabData.discountAmount)
                    // New tabs always start as drafts; clients cannot pre-finalize via sync.
                    status = TabStatus.ACTIVE
                    this.group = group
                }
                tabsById[tabUuid] = tabRepository.save(tab)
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
                if (tab.status == TabStatus.SETTLED || tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot modify items of a finalized or settled tab.")
                }
                existingItem.name = itemData.name
                existingItem.price = parseRequiredDecimal(itemData.price, "tabItem.price")
                existingItem.quantity = itemData.quantity
            } else {
                val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
                    ?: throw ForbiddenException("Unauthorized tab access for item")
                if (tab.status == TabStatus.SETTLED || tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot add items to a finalized or settled tab.")
                }

                val item = TabItem().apply {
                    id = itemUuid
                    this.tab = tab
                    name = itemData.name
                    price = parseRequiredDecimal(itemData.price, "tabItem.price")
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
                if (existingPart.tab.status == TabStatus.SETTLED || existingPart.tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot modify participants of a finalized or settled tab.")
                }
                existingPart.name = partData.name
                existingPart.isMe = partData.me
            } else {
                val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
                    ?: throw ForbiddenException("Unauthorized tab access for participant")
                if (tab.status == TabStatus.SETTLED || tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot add participants to a finalized or settled tab.")
                }

                val part = TabParticipant().apply {
                    id = partUuid
                    this.tab = tab
                    name = partData.name
                    isMe = partData.me
                    this.userId = partData.userId
                }
                tabParticipantRepository.save(part)
            }
        }

        // Post-process payer assigning for tabs since we needed participants saved first
        payload.tabs.forEach { tabData ->
            if (!tabData.payerId.isNullOrBlank()) {
                val tabUuid = UUID.fromString(tabData.id)
                val existingTab = tabsById[tabUuid]
                    ?: tabRepository.findById(tabUuid).orElse(null)
                if (existingTab != null) {
                    val payer = tabParticipantRepository.findById(UUID.fromString(tabData.payerId)).orElse(null)
                    if (payer != null && payer.tab.id == tabUuid) {
                        existingTab.payer = payer
                    }
                }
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
                existingSplit.amount = parseRequiredDecimal(splitData.amount, "itemSplit.amount")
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
                    amount = parseRequiredDecimal(splitData.amount, "itemSplit.amount")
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

        val groups = tabGroupRepository.findByOwnerIdAndUpdatedAtGreaterThan(userUuid, since)
        val groupParticipants = groupParticipantRepository.findByGroupOwnerIdAndUpdatedAtGreaterThan(userUuid, since)

        val tabs = tabRepository.findByUserIdAndUpdatedAtGreaterThan(userUuid, since)
        val tabItems = tabItemRepository.findByTabUserIdAndUpdatedAtGreaterThan(userUuid, since)
        val tabParticipants = tabParticipantRepository.findByTabUserIdAndUpdatedAtGreaterThan(userUuid, since)

        val itemSplits = itemSplitRepository.findByTabItemTabUserIdAndUpdatedAtGreaterThan(userUuid, since)

        val settlements = settlementRepository.findByTabUserIdAndUpdatedAtGreaterThan(userUuid, since)

        return SyncPullResponse(
            groups = groups.map {
                SyncGroupDto(
                    id = it.id.toString(),
                    name = it.name,
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: "",
                    deletedAt = it.deletedAt?.atOffset(ZoneOffset.UTC)?.toString(),
                    createdAt = it.createdAt?.atOffset(ZoneOffset.UTC)?.toString()
                )
            },
            groupParticipants = groupParticipants.map {
                SyncGroupParticipantDto(
                    id = it.id.toString(),
                    groupId = it.group.id.toString(),
                    name = it.name,
                    me = it.isMe,
                    userId = it.userId,
                    updatedAt = it.updatedAt?.atOffset(ZoneOffset.UTC)?.toString() ?: ""
                )
            },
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
                    createdAt = it.createdAt?.atOffset(ZoneOffset.UTC)?.toString(),
                    groupId = it.group?.id?.toString(),
                    payerId = it.payer?.id?.toString()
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
                    me = it.isMe,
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
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return BigDecimal.ZERO
        return try {
            BigDecimal(trimmed)
        } catch (_: NumberFormatException) {
            throw BadRequestException("Invalid numeric value: '$trimmed'")
        }
    }

    private fun parseRequiredDecimal(value: String?, field: String): BigDecimal {
        val trimmed = value?.trim()
        if (trimmed.isNullOrEmpty()) {
            throw BadRequestException("Missing required numeric field: $field")
        }
        return try {
            BigDecimal(trimmed)
        } catch (_: NumberFormatException) {
            throw BadRequestException("Invalid numeric value for $field")
        }
    }
}
