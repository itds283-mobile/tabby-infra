package com.chanakanlabs.tabby.dto

import com.chanakanlabs.tabby.constant.TabStatus
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Schema(description = "Compact tab summary used in dashboard and listing views")
data class TabSummaryResponse(
    @field:Schema(description = "Tab unique identifier")
    val id: UUID,
    @field:Schema(description = "Merchant or venue name", example = "Suki Teenoi")
    val merchantName: String,
    @field:Schema(description = "Tab date")
    val date: LocalDateTime,
    @field:Schema(description = "Total bill amount", example = "450.00")
    val totalBill: BigDecimal,
    @field:Schema(description = "Current tab status")
    val status: TabStatus,
    @field:Schema(description = "Number of participants on this tab", example = "4")
    val participantCount: Int,
    @field:Schema(description = "When the tab was created")
    val createdAt: LocalDateTime?,
)

@Schema(description = "Dashboard overview showing total owed amounts and recent tabs")
data class DashboardOverviewResponse(
    @field:Schema(description = "Total amount other participants owe the current user", example = "1250.50")
    val totalOwedToYou: BigDecimal,
    @field:Schema(description = "Total amount the current user owes to others", example = "320.00")
    val totalYouOwe: BigDecimal,
    @field:Schema(description = "Most recent tabs (up to 5)")
    val recentTabs: List<TabSummaryResponse>,
)
