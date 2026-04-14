package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.SettlementParticipantResponse
import com.chanakanlabs.tabby.dto.SettlementResponse
import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.repository.SettlementRepository
import com.chanakanlabs.tabby.repository.TabRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Service
class SettlementService(
    private val settlementRepository: SettlementRepository,
    private val tabRepository: TabRepository,
    private val slipVerificationService: SlipVerificationService
) {

    @Transactional
    fun payViaSlip(userId: String, settlementId: String, file: MultipartFile): Map<String, Any?> {
        val settlementUuid = UUID.fromString(settlementId)
        val settlement = settlementRepository.findById(settlementUuid)
            .orElseThrow { NotFoundException("Settlement not found") }

        // Must be a valid participant trying to pay
        // We'll enforce that the authed user is the debtor in future iterations
        // if (settlement.fromParticipant.userId != userId) ...

        if (settlement.settledAt != null) {
            throw ForbiddenException("Settlement is already paid.")
        }

        // Share the core slip verification engine with Guest/Stateless endpoint
        val verificationResult = slipVerificationService.verifySlip(file)
        
        val isSuccess = verificationResult["success"] as? Boolean ?: false
        if (!isSuccess) {
            val msg = verificationResult["message"]
            throw ForbiddenException("Slip verification failed: $msg")
        }

        val data = verificationResult["data"] as? Map<*, *>
        val qrAmount = data?.get("qrAmount") as? Double
        
        // Verify Amount matches
        if (qrAmount == null || BigDecimal(qrAmount).compareTo(settlement.amount) != 0) {
            throw ForbiddenException("Slip amount ($qrAmount) does not match settlement amount (\${settlement.amount}).")
        }

        // Mark successfully paid
        return markSettledInternal(settlement.id!!)
    }

    @Transactional
    fun markSettled(userId: String, settlementId: String): Map<String, Any?> {
        val settlementUuid = UUID.fromString(settlementId)
        val settlement = settlementRepository.findById(settlementUuid)
            .orElseThrow { NotFoundException("Settlement not found") }

        // Only the Creditor (tab owner) can manually mark as cash paid
        if (settlement.tab.user.id.toString() != userId) {
            throw ForbiddenException("Only the creditor who owns the tab can manually mark cash as paid")
        }

        return markSettledInternal(settlement.id!!)
    }

    private fun markSettledInternal(settlementUuid: UUID): Map<String, Any?> {
        val settlement = settlementRepository.findById(settlementUuid).orElseThrow()
        
        settlement.settledAt = LocalDateTime.now()
        settlementRepository.save(settlement)

        val unsettledCount = settlementRepository.countByTabIdAndSettledAtIsNull(settlement.tab.id!!)

        if (unsettledCount == 0L) {
            val tab = settlement.tab
            tab.status = TabStatus.SETTLED
            tabRepository.save(tab)
        }

        return mapOf(
            "id" to settlement.id!!,
            "amount" to settlement.amount,
            "settledAt" to settlement.settledAt
        )
    }

    @Transactional(readOnly = true)
    fun getHistory(userId: String): List<SettlementResponse> {
        val settlements = settlementRepository.findByTabUserId(UUID.fromString(userId))
            .sortedByDescending { it.createdAt }

        return settlements.map { s ->
            SettlementResponse(
                id = s.id!!,
                tabId = s.tab.id!!,
                merchantName = s.tab.merchantName,
                fromParticipant = SettlementParticipantResponse(s.fromParticipant.id!!, s.fromParticipant.name),
                toParticipant = SettlementParticipantResponse(s.toParticipant.id!!, s.toParticipant.name),
                amount = s.amount,
                settledAt = s.settledAt,
                createdAt = s.createdAt
            )
        }
    }
}
