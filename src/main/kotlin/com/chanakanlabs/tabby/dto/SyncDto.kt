package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import com.chanakanlabs.tabby.constant.TabStatus


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncTabDto(
    val id: String,
    val updatedAt: String,
    val merchantName: String,
    val date: String,
    val totalBill: String,
    val status: TabStatus,
    val deletedAt: String? = null,
    val createdAt: String? = null
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncTabItemDto(
    val id: String,
    val tabId: String,
    val name: String,
    val price: String,
    val quantity: Int,
    val updatedAt: String = ""
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncTabParticipantDto(
    val id: String,
    val tabId: String,
    val name: String,
    val isMe: Boolean,
    val userId: String? = null,
    val updatedAt: String = ""
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncItemSplitDto(
    val id: String,
    val tabItemId: String,
    val participantId: String,
    val amount: String,
    val updatedAt: String = ""
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncSettlementDto(
    val id: String,
    val tabId: String,
    val fromParticipantId: String,
    val toParticipantId: String,
    val amount: String,
    val settledAt: String? = null,
    val updatedAt: String = ""
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncPushRequest(
    val tabs: List<SyncTabDto> = emptyList(),
    val tabItems: List<SyncTabItemDto> = emptyList(),
    val tabParticipants: List<SyncTabParticipantDto> = emptyList(),
    val itemSplits: List<SyncItemSplitDto> = emptyList(),
    val settlements: List<SyncSettlementDto> = emptyList(),
    val lastSyncTimestamp: String = ""
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncPullRequest(
    val lastSyncTimestamp: String? = null
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncPushResponse(
    val success: Boolean,
    val syncedAt: String
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SyncPullResponse(
    val tabs: List<SyncTabDto>,
    val tabItems: List<SyncTabItemDto>,
    val tabParticipants: List<SyncTabParticipantDto>,
    val itemSplits: List<SyncItemSplitDto>,
    val settlements: List<SyncSettlementDto>,
    val syncedAt: String
)

