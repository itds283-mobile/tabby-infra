package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import com.chanakanlabs.tabby.constant.TabStatus


@Schema(description = "Tab payload used for sync operations")
data class SyncTabDto(
    val id: String,
    val updatedAt: String,
    val merchantName: String,
    val date: String,
    val totalBill: String,
    val taxAmount: String = "0.00",
    val vatInclusive: Boolean = true,
    val serviceChargeAmount: String = "0.00",
    val discountAmount: String = "0.00",
    val status: TabStatus,
    val deletedAt: String? = null,
    val createdAt: String? = null
)


@Schema(description = "Tab item payload used for sync operations")
data class SyncTabItemDto(
    val id: String,
    val tabId: String,
    val name: String,
    val price: String,
    val quantity: Int,
    val updatedAt: String = ""
)


@Schema(description = "Tab participant payload used for sync operations")
data class SyncTabParticipantDto(
    val id: String,
    val tabId: String,
    val name: String,
    val isMe: Boolean,
    val userId: String? = null,
    val updatedAt: String = ""
)


@Schema(description = "Item split payload used for sync operations")
data class SyncItemSplitDto(
    val id: String,
    val tabItemId: String,
    val participantId: String,
    val amount: String,
    val updatedAt: String = ""
)


@Schema(description = "Settlement payload used for sync operations")
data class SyncSettlementDto(
    val id: String,
    val tabId: String,
    val fromParticipantId: String,
    val toParticipantId: String,
    val amount: String,
    val settledAt: String? = null,
    val updatedAt: String = ""
)


@Schema(description = "Request payload for pushing local sync changes")
data class SyncPushRequest(
    val tabs: List<SyncTabDto> = emptyList(),
    val tabItems: List<SyncTabItemDto> = emptyList(),
    val tabParticipants: List<SyncTabParticipantDto> = emptyList(),
    val itemSplits: List<SyncItemSplitDto> = emptyList(),
    val settlements: List<SyncSettlementDto> = emptyList(),
    val lastSyncTimestamp: String = ""
)


@Schema(description = "Request payload for pulling remote sync changes")
data class SyncPullRequest(
    val lastSyncTimestamp: String? = null
)


@Schema(description = "Response returned after pushing sync changes")
data class SyncPushResponse(
    val success: Boolean,
    val syncedAt: String
)


@Schema(description = "Response returned after pulling sync changes")
data class SyncPullResponse(
    val tabs: List<SyncTabDto>,
    val tabItems: List<SyncTabItemDto>,
    val tabParticipants: List<SyncTabParticipantDto>,
    val itemSplits: List<SyncItemSplitDto>,
    val settlements: List<SyncSettlementDto>,
    val syncedAt: String
)

