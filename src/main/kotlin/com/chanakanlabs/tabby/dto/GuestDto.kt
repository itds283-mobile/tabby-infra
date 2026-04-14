package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import java.math.BigDecimal


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestCalculateRequest(
    val items: List<GuestItemRequest>
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestItemRequest(
    val name: String,
    val price: BigDecimal,
    val assignees: List<String> // Participant names
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestCalculateResponse(
    val splits: List<GuestItemSplitResponse>
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestItemSplitResponse(
    val itemName: String,
    val splitAmount: BigDecimal,
    val assignees: List<GuestSplitAssignee>
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestSplitAssignee(
    val name: String,
    val amountPaid: BigDecimal
)
