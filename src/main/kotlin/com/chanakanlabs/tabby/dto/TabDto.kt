package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import com.chanakanlabs.tabby.constant.TabStatus
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


@Schema(description = "Request payload for assigning item splits within a tab")
data class ItemSplitAssignmentRequest(
    @field:NotBlank val tabItemId: String,
    @field:NotBlank val participantId: String,
    @field:Min(0) val amount: BigDecimal
)


@Schema(description = "Request payload for splitting a tab across participants")
data class SplitTabRequest(
    @field:Valid val splits: List<ItemSplitAssignmentRequest> = emptyList()
)


@Schema(description = "Split result for a single tab item assignment")
data class TabItemSplitResponse(
    val id: UUID,
    val participantId: UUID,
    val participantName: String,
    val amount: BigDecimal
)


@Schema(description = "Tab item with its assigned participant splits")
data class TabItemResponse(
    val id: UUID,
    val name: String,
    val price: BigDecimal,
    val quantity: Int,
    val splits: List<TabItemSplitResponse>
)


@Schema(description = "Participant associated with a tab")
data class TabParticipantResponse(
    val id: UUID,
    val name: String,
    val isMe: Boolean,
    val userId: String?
)


@Schema(description = "Complete tab details including items, participants, settlements, and the current user's share")
data class TabResponse(
    val id: UUID,
    val merchantName: String,
    val date: LocalDateTime,
    val totalBill: BigDecimal,
    val taxAmount: BigDecimal,
    val vatInclusive: Boolean,
    val serviceChargeAmount: BigDecimal,
    val discountAmount: BigDecimal,
    val status: TabStatus,
    val receiptImageUrl: String?,
    val createdAt: LocalDateTime?,
    val updatedAt: LocalDateTime?,
    val items: List<TabItemResponse>,
    val participants: List<TabParticipantResponse>,
    val settlements: List<SettlementResponse>,
    val yourShare: BigDecimal
)
