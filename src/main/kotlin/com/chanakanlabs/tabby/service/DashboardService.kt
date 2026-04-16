package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.DashboardOverviewResponse
import com.chanakanlabs.tabby.dto.TabSummaryResponse
import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.entity.Tab
import com.chanakanlabs.tabby.repository.SettlementRepository
import com.chanakanlabs.tabby.repository.TabRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@Service
class DashboardService(
    private val tabRepository: TabRepository,
    private val settlementRepository: SettlementRepository,
) {

    @Transactional(readOnly = true)
    fun getOverview(userId: String): DashboardOverviewResponse {
        val userUuid = UUID.fromString(userId)

        // Calculate total owed to the user (unsettled settlements where user is the creditor)
        val userTabs = tabRepository.findByUserId(userUuid)
        val userTabIds = userTabs.mapNotNull { it.id }

        var totalOwedToYou = BigDecimal.ZERO
        var totalYouOwe = BigDecimal.ZERO

        for (tab in userTabs) {
            val settlements = tab.settlements
            for (settlement in settlements) {
                if (settlement.settledAt != null) continue

                val isCreditor = settlement.toParticipant.isMe
                val isDebtor = settlement.fromParticipant.isMe

                if (isCreditor) {
                    totalOwedToYou = totalOwedToYou.add(settlement.amount)
                } else if (isDebtor) {
                    totalYouOwe = totalYouOwe.add(settlement.amount)
                }
            }
        }

        // Grab recent tabs (up to 5, ordered by most recent)
        val recentTabs = userTabs
            .sortedByDescending { it.updatedAt ?: it.createdAt }
            .take(5)
            .map { toTabSummary(it) }

        return DashboardOverviewResponse(
            totalOwedToYou = totalOwedToYou,
            totalYouOwe = totalYouOwe,
            recentTabs = recentTabs,
        )
    }

    @Transactional(readOnly = true)
    fun listTabs(userId: String, status: TabStatus?): List<TabSummaryResponse> {
        val userUuid = UUID.fromString(userId)

        val tabs = if (status != null) {
            tabRepository.findByUserIdAndStatus(userUuid, status)
        } else {
            tabRepository.findByUserId(userUuid)
        }

        return tabs
            .sortedByDescending { it.updatedAt ?: it.createdAt }
            .map { toTabSummary(it) }
    }

    private fun toTabSummary(tab: Tab): TabSummaryResponse {
        return TabSummaryResponse(
            id = tab.id!!,
            merchantName = tab.merchantName,
            date = tab.date,
            totalBill = tab.totalBill,
            status = tab.status,
            participantCount = tab.participants.size,
            createdAt = tab.createdAt,
        )
    }
}
