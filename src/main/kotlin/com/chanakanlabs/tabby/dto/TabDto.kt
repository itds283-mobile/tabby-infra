package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import com.chanakanlabs.tabby.constant.TabStatus
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class ItemSplitAssignmentRequest(
    @field:NotBlank val tabItemId: String,
    @field:NotBlank val participantId: String,
    @field:Min(0) val amount: BigDecimal
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SplitTabRequest(
    @field:Valid val splits: List<ItemSplitAssignmentRequest> = emptyList()
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class TabItemSplitResponse(
    val id: UUID,
    val participantId: UUID,
    val participantName: String,
    val amount: BigDecimal
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class TabItemResponse(
    val id: UUID,
    val name: String,
    val price: BigDecimal,
    val quantity: Int,
    val splits: List<TabItemSplitResponse>
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class TabParticipantResponse(
    val id: UUID,
    val name: String,
    val isMe: Boolean,
    val userId: String?
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class TabResponse(
    val id: UUID,
    val merchantName: String,
    val date: LocalDateTime,
    val totalBill: BigDecimal,
    val status: TabStatus,
    val receiptImageUrl: String?,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
    val items: List<TabItemResponse>,
    val participants: List<TabParticipantResponse>,
    val settlements: List<SettlementResponse>,
    val yourShare: BigDecimal
)
