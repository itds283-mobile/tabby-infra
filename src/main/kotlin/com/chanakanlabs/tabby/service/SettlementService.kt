package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.SettlementParticipantResponse
import com.chanakanlabs.tabby.dto.SettlementResponse
import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.repository.SettlementRepository
import com.chanakanlabs.tabby.repository.TabRepository
import org.slf4j.LoggerFactory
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

    private val logger = LoggerFactory.getLogger(SettlementService::class.java)

    @Transactional
    fun payViaSlip(userId: String, settlementId: String, file: MultipartFile): SettlementResponse {
        val settlementUuid = UUID.fromString(settlementId)
        val settlement = settlementRepository.findById(settlementUuid)
            .orElseThrow { NotFoundException("Settlement not found") }

        // Only the debtor (fromParticipant) may submit a slip to settle their own debt.
        val debtorUserId = settlement.fromParticipant.userId
        if (debtorUserId.isNullOrBlank() || debtorUserId != userId) {
            logger.warn(
                "Unauthorized slip payment attempt: settlementId={}, requesterUserId={}, debtorUserId={}",
                settlementId,
                userId,
                debtorUserId ?: "-",
            )
            throw ForbiddenException("Only the debtor may pay this settlement via slip.")
        }

        if (settlement.settledAt != null) {
            throw ForbiddenException("Settlement is already paid.")
        }

        // Verify the slip via the RDCW API
        val verificationResult = slipVerificationService.verifySlip(file)

        if (!verificationResult.success) {
            logger.warn(
                "Slip verification rejected for settlementId={}: {}",
                settlementId,
                verificationResult.message,
            )
            throw ForbiddenException("Slip verification failed. Please check the slip and try again.")
        }

        val slipAmount = verificationResult.data?.amount

        // Compare with matched scale so 100.0 and 100.00 are treated equal.
        val amountsMatch = slipAmount != null &&
            slipAmount.stripTrailingZeros().compareTo(settlement.amount.stripTrailingZeros()) == 0
        if (!amountsMatch) {
            logger.warn(
                "Slip amount mismatch: settlementId={}, expected={}, slip={}",
                settlementId,
                settlement.amount,
                slipAmount ?: "-",
            )
            throw ForbiddenException("Slip amount does not match the requested settlement amount.")
        }

        // Mark successfully paid
        return markSettledInternal(settlement.id!!)
    }

    @Transactional
    fun markSettled(userId: String, settlementId: String): SettlementResponse {
        val settlementUuid = UUID.fromString(settlementId)
        val settlement = settlementRepository.findById(settlementUuid)
            .orElseThrow { NotFoundException("Settlement not found") }

        // Only the Creditor (tab owner) can manually mark as cash paid
        if (settlement.tab.user.id.toString() != userId) {
            throw ForbiddenException("Only the creditor who owns the tab can manually mark cash as paid")
        }

        return markSettledInternal(settlement.id!!)
    }

    private fun markSettledInternal(settlementUuid: UUID): SettlementResponse {
        val settlement = settlementRepository.findById(settlementUuid).orElseThrow()
        
        settlement.settledAt = LocalDateTime.now()
        settlementRepository.save(settlement)

        val unsettledCount = settlementRepository.countByTabIdAndSettledAtIsNull(settlement.tab.id!!)

        if (unsettledCount == 0L) {
            val tab = settlement.tab
            tab.status = TabStatus.SETTLED
            tabRepository.save(tab)
        }

        return SettlementResponse(
            id = settlement.id!!,
            tabId = settlement.tab.id!!,
            merchantName = settlement.tab.merchantName,
            fromParticipant = SettlementParticipantResponse(
                settlement.fromParticipant.id!!,
                settlement.fromParticipant.name
            ),
            toParticipant = SettlementParticipantResponse(
                settlement.toParticipant.id!!,
                settlement.toParticipant.name
            ),
            amount = settlement.amount,
            settledAt = settlement.settledAt,
            createdAt = settlement.createdAt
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
