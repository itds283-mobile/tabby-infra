package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import java.math.BigDecimal


@Schema(description = "Request payload for guest split calculations")
data class GuestCalculateRequest(
    val items: List<GuestItemRequest>
)


@Schema(description = "Single item used in guest split calculations")
data class GuestItemRequest(
    val name: String,
    val price: BigDecimal,
    val assignees: List<String> // Participant names
)


@Schema(description = "Response containing guest split calculations")
data class GuestCalculateResponse(
    val splits: List<GuestItemSplitResponse>
)


@Schema(description = "Calculated split for a single guest item")
data class GuestItemSplitResponse(
    val itemName: String,
    val splitAmount: BigDecimal,
    val assignees: List<GuestSplitAssignee>
)


@Schema(description = "Participant share in a guest split calculation")
data class GuestSplitAssignee(
    val name: String,
    val amountPaid: BigDecimal
)
