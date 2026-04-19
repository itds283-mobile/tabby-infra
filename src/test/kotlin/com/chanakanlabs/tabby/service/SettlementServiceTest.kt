package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.dto.SlipVerificationData
import com.chanakanlabs.tabby.dto.SlipVerificationResponse
import com.chanakanlabs.tabby.entity.Settlement
import com.chanakanlabs.tabby.entity.Tab
import com.chanakanlabs.tabby.entity.TabParticipant
import com.chanakanlabs.tabby.entity.User
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.repository.SettlementRepository
import com.chanakanlabs.tabby.repository.TabRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.web.multipart.MultipartFile
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

/**
 * Regression tests for the most security-sensitive settlement flows.
 *
 * These tests exist specifically to prevent re-introducing known prior bugs:
 *  - CVE-grade authorization bypass in `payViaSlip` where any authenticated user
 *    could settle any other user's debt (see AGENTS.md "Critical invariants").
 *  - Silent acceptance of a slip whose amount differed only by BigDecimal scale.
 *
 * If you find yourself relaxing any assertion here, stop and re-read the
 * architecture notes — chances are you are removing a load-bearing guard.
 */
class SettlementServiceTest {

    private val settlementRepository = mockk<SettlementRepository>(relaxed = true)
    private val tabRepository = mockk<TabRepository>(relaxed = true)
    private val slipVerificationService = mockk<SlipVerificationService>()
    private val file = mockk<MultipartFile>(relaxed = true)

    private val service = SettlementService(
        settlementRepository = settlementRepository,
        tabRepository = tabRepository,
        slipVerificationService = slipVerificationService,
    )

    private val creditorUserId = UUID.randomUUID()
    private val debtorUserId = UUID.randomUUID()
    private val strangerUserId = UUID.randomUUID()

    private fun fixtureSettlement(
        fromUserId: UUID? = debtorUserId,
        amount: BigDecimal = BigDecimal("100.00"),
        status: TabStatus = TabStatus.FINALIZED,
        settledAt: LocalDateTime? = null,
    ): Settlement {
        val owner = User().apply { id = creditorUserId }
        val tab = Tab().apply {
            id = UUID.randomUUID()
            user = owner
            merchantName = "Test"
            this.status = status
        }
        val fromParticipant = TabParticipant().apply {
            id = UUID.randomUUID()
            this.tab = tab
            name = "Debtor"
            userId = fromUserId?.toString()
        }
        val toParticipant = TabParticipant().apply {
            id = UUID.randomUUID()
            this.tab = tab
            name = "Me"
            userId = creditorUserId.toString()
            isMe = true
        }
        return Settlement().apply {
            id = UUID.randomUUID()
            this.tab = tab
            this.fromParticipant = fromParticipant
            this.toParticipant = toParticipant
            this.amount = amount
            this.settledAt = settledAt
        }
    }

    @Test
    fun `payViaSlip rejects callers who are not the debtor`() {
        val settlement = fixtureSettlement()
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)

        assertThrows(ForbiddenException::class.java) {
            service.payViaSlip(strangerUserId.toString(), settlement.id!!.toString(), file)
        }
    }

    @Test
    fun `payViaSlip rejects guest debtors whose participant userId is null`() {
        // A guest participant (no backend userId) must not be able to pay even if they
        // happen to know the settlement id.
        val settlement = fixtureSettlement(fromUserId = null)
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)

        assertThrows(ForbiddenException::class.java) {
            service.payViaSlip(debtorUserId.toString(), settlement.id!!.toString(), file)
        }
    }

    @Test
    fun `payViaSlip rejects a settlement that is already marked paid`() {
        val settlement = fixtureSettlement(settledAt = LocalDateTime.now())
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)

        assertThrows(ForbiddenException::class.java) {
            service.payViaSlip(debtorUserId.toString(), settlement.id!!.toString(), file)
        }
    }

    @Test
    fun `payViaSlip rejects slips whose amount differs from the settlement`() {
        val settlement = fixtureSettlement(amount = BigDecimal("100.00"))
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)
        every { slipVerificationService.verifySlip(file) } returns SlipVerificationResponse(
            success = true,
            message = "ok",
            data = SlipVerificationData(amount = BigDecimal("50.00")),
        )

        assertThrows(ForbiddenException::class.java) {
            service.payViaSlip(debtorUserId.toString(), settlement.id!!.toString(), file)
        }
    }

    @Test
    fun `payViaSlip accepts slip amounts that differ only in trailing zero scale`() {
        // Guard against the old bug where 100.0 and 100.00 were treated as mismatched
        // because BigDecimal.compareTo was invoked without stripping trailing zeros.
        val settlement = fixtureSettlement(amount = BigDecimal("100.00"))
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)
        every { slipVerificationService.verifySlip(file) } returns SlipVerificationResponse(
            success = true,
            message = "ok",
            data = SlipVerificationData(amount = BigDecimal("100.0")),
        )
        every { settlementRepository.countByTabIdAndSettledAtIsNull(any()) } returns 1L

        val saved = slot<Settlement>()
        every { settlementRepository.save(capture(saved)) } answers { saved.captured }

        val result = service.payViaSlip(debtorUserId.toString(), settlement.id!!.toString(), file)

        assertNotNull(result.settledAt)
    }

    @Test
    fun `payViaSlip bubbles verification failures as Forbidden without leaking upstream details`() {
        val settlement = fixtureSettlement()
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)
        every { slipVerificationService.verifySlip(file) } returns SlipVerificationResponse(
            success = false,
            message = "RDCW internal error: stack trace: ...",
        )

        val ex = assertThrows(ForbiddenException::class.java) {
            service.payViaSlip(debtorUserId.toString(), settlement.id!!.toString(), file)
        }

        // The client-facing message must not echo upstream error text.
        val message = ex.message ?: ""
        assert(!message.contains("RDCW")) { "Client-facing error leaked upstream detail: $message" }
        assert(!message.contains("stack trace")) { "Client-facing error leaked upstream detail: $message" }
    }

    @Test
    fun `markSettled rejects callers who do not own the tab`() {
        val settlement = fixtureSettlement()
        every { settlementRepository.findById(settlement.id!!) } returns Optional.of(settlement)

        assertThrows(ForbiddenException::class.java) {
            service.markSettled(strangerUserId.toString(), settlement.id!!.toString())
        }
    }
}
