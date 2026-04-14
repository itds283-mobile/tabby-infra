package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema

import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SettlementParticipantResponse(
    val id: UUID,
    val name: String
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class SettlementResponse(
    val id: UUID,
    val tabId: UUID,
    val merchantName: String? = null,
    val fromParticipant: SettlementParticipantResponse,
    val toParticipant: SettlementParticipantResponse,
    val amount: BigDecimal,
    val settledAt: LocalDateTime?,
    val createdAt: LocalDateTime? = null
)
