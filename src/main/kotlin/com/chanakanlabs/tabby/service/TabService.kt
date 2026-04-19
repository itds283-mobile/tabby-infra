package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.*
import com.chanakanlabs.tabby.entity.*
import com.chanakanlabs.tabby.constant.*
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.repository.*
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID

@Service
class TabService(
    private val tabRepository: TabRepository,
    private val userRepository: UserRepository,
    private val tabItemRepository: TabItemRepository,
    private val tabParticipantRepository: TabParticipantRepository,
    private val itemSplitRepository: ItemSplitRepository,
    private val settlementRepository: SettlementRepository,
    private val mediaStorageService: MediaStorageService,
    private val concurrencyGuardService: ConcurrencyGuardService,
) {

    private val logger = LoggerFactory.getLogger(TabService::class.java)

    @Transactional(readOnly = true)
    fun getTabDetail(userId: String, tabId: String): TabResponse {
        val tabUuid = UUID.fromString(tabId)
        val userUuid = UUID.fromString(userId)

        val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
            ?: throw NotFoundException("Tab not found")

        return serializeTab(tab, userId)
    }

    @Transactional
    fun splitTab(userId: String, tabId: String, request: SplitTabRequest): TabResponse {
        return concurrencyGuardService.withPerKeyPermitOrNull("tabs.split:$userId", maxPermits = 2) {
            val startedAtNanos = System.nanoTime()
            val tabUuid = UUID.fromString(tabId)
            val userUuid = UUID.fromString(userId)

            val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
                ?: throw NotFoundException("Tab not found")

            logger.info(
                "Split tab started: tabId={}, userId={}, requestSplits={}, items={}, participants={}",
                tabId,
                userId,
                request.splits.size,
                tab.items.size,
                tab.participants.size,
            )

            try {
                if (tab.status == TabStatus.SETTLED || tab.status == TabStatus.FINALIZED) {
                    throw ForbiddenException("Cannot re-split a tab that is already settled or finalized.")
                }

                val existingSplits = itemSplitRepository.findByTabItemTabId(tabUuid)
                itemSplitRepository.deleteAll(existingSplits)

                tab.items.forEach { it.splits.clear() }
                tab.participants.forEach { it.splits.clear() }

                logger.info("Split tab removed {} existing split(s) for tabId={}", existingSplits.size, tabId)

                val itemSplitRequests = request.splits.groupBy { it.tabItemId }
                logger.info("Split tab rebuilding {} item group(s) for tabId={}", itemSplitRequests.size, tabId)

                var createdSplitCount = 0
                itemSplitRequests.forEach { (tabItemIdString, splits) ->
                    logger.debug(
                        "Split tab processing item {} with {} assignment(s) for tabId={}",
                        tabItemIdString,
                        splits.size,
                        tabId,
                    )

                    val tabItemUuid = UUID.fromString(tabItemIdString)
                    val tabItem = tab.items.find { it.id == tabItemUuid }

                    if (tabItem != null && splits.isNotEmpty()) {
                        val splitAmounts = calculateSplitAmounts(tabItem.price, splits.size)
                        var createdForItem = 0

                        splits.forEachIndexed { index, splitReq ->
                            val participantUuid = UUID.fromString(splitReq.participantId)
                            val participant = tab.participants.find { it.id == participantUuid }

                            if (participant != null) {
                                val split = ItemSplit().apply {
                                    this.tabItem = tabItem
                                    this.participant = participant
                                    amount = splitAmounts[index]
                                }
                                itemSplitRepository.save(split)
                                tabItem.splits.add(split)
                                participant.splits.add(split)
                                createdSplitCount++
                                createdForItem++
                            } else {
                                logger.debug(
                                    "Split tab skipped participant {} for item {} because the participant was not found",
                                    splitReq.participantId,
                                    tabItemIdString,
                                )
                            }
                        }

                        logger.debug(
                            "Split tab finished item {} with {} created split(s) for tabId={}",
                            tabItemIdString,
                            createdForItem,
                            tabId,
                        )
                    } else {
                        logger.debug(
                            "Split tab skipped item {} because it was missing or had no assignments for tabId={}",
                            tabItemIdString,
                            tabId,
                        )
                    }
                }

                tabRepository.flush()
                logger.info("Split tab flushed {} new split(s) for tabId={}", createdSplitCount, tabId)

                val generatedSettlementCount = generateSettlements(tabUuid, tab)
                logger.info("Split tab generated {} settlement(s) for tabId={}", generatedSettlementCount, tabId)

                val response = serializeTab(tab, userId)
                val elapsedMs = (System.nanoTime() - startedAtNanos) / 1_000_000
                logger.info(
                    "Split tab completed for tabId={} in {} ms with {} split(s) and {} settlement(s)",
                    tabId,
                    elapsedMs,
                    createdSplitCount,
                    generatedSettlementCount,
                )
                response
            } catch (ex: Exception) {
                val elapsedMs = (System.nanoTime() - startedAtNanos) / 1_000_000
                logger.error("Split tab failed for tabId={} after {} ms", tabId, elapsedMs, ex)
                throw ex
            }
        } ?: throw ResponseStatusException(
            HttpStatus.TOO_MANY_REQUESTS,
            "Too many split requests in progress. Please retry shortly.",
        )
    }

    @Transactional
    fun updateReceiptImage(userId: String, tabId: String, file: MultipartFile): TabResponse {
        val tabUuid = UUID.fromString(tabId)
        val userUuid = UUID.fromString(userId)

        val tab = tabRepository.findByUserIdAndId(userUuid, tabUuid)
            ?: throw NotFoundException("Tab not found")

        val storedMedia = mediaStorageService.storeReceipt(userUuid, tabUuid, file)
        tab.receiptImageUrl = storedMedia.objectKey

        return serializeTab(tabRepository.save(tab), userId)
    }

    private fun generateSettlements(tabId: UUID, tab: Tab): Int {
        val oldSettlements = settlementRepository.findByTabId(tabId)
        settlementRepository.deleteAll(oldSettlements)
        tab.settlements.clear()

        val participantTotals = calculateParticipantTotals(tab)

        val meParticipant = tab.payer ?: tab.participants.find { it.isMe } ?: return 0

        var settlementCount = 0

        for ((participantId, total) in participantTotals) {
            if (participantId == meParticipant.id) continue
            if (total <= BigDecimal.ZERO) continue

            val fromParticipant = tab.participants.find { it.id == participantId }
            if (fromParticipant == null) {
                logger.warn(
                    "Skipping settlement: participant {} not found on tab {}",
                    participantId,
                    tabId,
                )
                continue
            }

            val settlement = Settlement().apply {
                this.tab = tab
                this.fromParticipant = fromParticipant
                this.toParticipant = meParticipant
                amount = total
            }
            settlementRepository.save(settlement)
            tab.settlements.add(settlement)
            settlementCount++
        }

        return settlementCount
    }

    private fun serializeTab(tab: Tab, userId: String): TabResponse {
        val participantTotals = calculateParticipantTotals(tab)

        val items = tab.items.map { item ->
            TabItemResponse(
                id = item.id!!,
                name = item.name,
                price = item.price,
                quantity = item.quantity,
                splits = item.splits.map { s ->
                    TabItemSplitResponse(
                        id = s.id!!,
                        participantId = s.participant.id!!,
                        participantName = s.participant.name,
                        amount = s.amount
                    )
                }
            )
        }

        val participants = tab.participants.map { p ->
            TabParticipantResponse(
                id = p.id!!,
                name = p.name,
                isMe = p.isMe,
                userId = p.userId
            )
        }

        val settlements = tab.settlements.map { s ->
            SettlementResponse(
                id = s.id!!,
                tabId = s.tab.id!!,
                fromParticipant = SettlementParticipantResponse(s.fromParticipant.id!!, s.fromParticipant.name),
                toParticipant = SettlementParticipantResponse(s.toParticipant.id!!, s.toParticipant.name),
                amount = s.amount,
                settledAt = s.settledAt,
                createdAt = s.createdAt
            )
        }

        val meParticipant = tab.participants.find { it.isMe }
        val yourShare = if (meParticipant?.id != null) {
            participantTotals[meParticipant.id!!] ?: BigDecimal.ZERO
        } else {
            BigDecimal.ZERO
        }

        return TabResponse(
            id = tab.id!!,
            merchantName = tab.merchantName,
            date = tab.date,
            totalBill = tab.totalBill,
            taxAmount = tab.taxAmount,
            vatInclusive = tab.vatInclusive,
            serviceChargeAmount = tab.serviceChargeAmount,
            discountAmount = tab.discountAmount,
            status = tab.status,
            receiptImageUrl = mediaStorageService.resolveMediaReference(tab.receiptImageUrl),
            createdAt = tab.createdAt,
            updatedAt = tab.updatedAt,
            items = items,
            participants = participants,
            settlements = settlements,
            yourShare = yourShare
        )
    }

    private fun calculateParticipantTotals(tab: Tab): Map<UUID, BigDecimal> {
        val participantTotals = mutableMapOf<UUID, BigDecimal>()
        tab.participants.forEach { participant ->
            participantTotals[participant.id!!] = BigDecimal.ZERO
        }

        tab.items.forEach { item ->
            item.splits.forEach { split ->
                val participantId = split.participant.id!!
                val current = participantTotals[participantId] ?: BigDecimal.ZERO
                participantTotals[participantId] = current + split.amount
            }
        }

        val itemWeights = tab.participants.map { participant ->
            participantTotals[participant.id!!] ?: BigDecimal.ZERO
        }

        val baseTotal = participantTotals.values.fold(BigDecimal.ZERO, BigDecimal::add)
        val targetTotal = if (tab.totalBill > BigDecimal.ZERO) {
            tab.totalBill
        } else {
            baseTotal + tab.serviceChargeAmount - tab.discountAmount + if (tab.vatInclusive) BigDecimal.ZERO else tab.taxAmount
        }

        val adjustment = targetTotal - baseTotal
        if (adjustment.compareTo(BigDecimal.ZERO) != 0 && itemWeights.isNotEmpty()) {
            val allocations = allocateProportionalAmounts(adjustment.abs(), itemWeights)
            val direction = if (adjustment > BigDecimal.ZERO) BigDecimal.ONE else BigDecimal.ONE.negate()

            tab.participants.forEachIndexed { index, participant ->
                val participantId = participant.id!!
                val current = participantTotals[participantId] ?: BigDecimal.ZERO
                participantTotals[participantId] = current + (allocations[index] * direction)
            }
        }

        return participantTotals
    }

    private fun allocateProportionalAmounts(
        totalAmount: BigDecimal,
        weights: List<BigDecimal>
    ): List<BigDecimal> {
        if (weights.isEmpty()) return emptyList()
        if (totalAmount <= BigDecimal.ZERO) return List(weights.size) { BigDecimal.ZERO }

        val totalWeight = weights.fold(BigDecimal.ZERO, BigDecimal::add)
        if (totalWeight <= BigDecimal.ZERO) {
            return calculateSplitAmounts(totalAmount, weights.size)
        }

        val targetCents = totalAmount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        val shares = weights.mapIndexed { index, weight ->
            val exactShare = totalAmount.multiply(weight).divide(totalWeight, 12, RoundingMode.HALF_UP)
            val shareInCents = exactShare.movePointRight(2)
            val floorCents = shareInCents.setScale(0, RoundingMode.DOWN).toLong()
            val fraction = shareInCents.subtract(BigDecimal.valueOf(floorCents))
            WeightedShare(index, floorCents, fraction)
        }.toMutableList()

        var allocatedCents = shares.fold(0L) { sum, share -> sum + share.floorCents }
        var remainder = (targetCents - allocatedCents).toInt()
        if (remainder > 0) {
            shares.sortWith(compareByDescending<WeightedShare> { it.fraction }.thenBy { it.index })
            var position = 0
            while (remainder > 0) {
                shares[position % shares.size].floorCents += 1
                remainder -= 1
                position += 1
            }
            shares.sortBy { it.index }
        }

        return shares.map { BigDecimal.valueOf(it.floorCents, 2) }
    }

    fun calculateStatelessSplits(request: GuestCalculateRequest): GuestCalculateResponse {
        val splitsResponse = request.items.map { itemReq ->
            if (itemReq.assignees.isEmpty()) {
                return@map GuestItemSplitResponse(
                    itemName = itemReq.name,
                    splitAmount = BigDecimal.ZERO,
                    assignees = emptyList()
                )
            }

            val splitAmounts = calculateSplitAmounts(itemReq.price, itemReq.assignees.size)
            val baseSplitAmount = if (splitAmounts.isNotEmpty()) splitAmounts.last() else BigDecimal.ZERO

            val assignees = itemReq.assignees.mapIndexed { index, name ->
                GuestSplitAssignee(name = name, amountPaid = splitAmounts[index])
            }

            GuestItemSplitResponse(
                itemName = itemReq.name,
                splitAmount = baseSplitAmount,
                assignees = assignees
            )
        }

        return GuestCalculateResponse(splits = splitsResponse)
    }

    private fun calculateSplitAmounts(totalAmount: BigDecimal, participantCount: Int): List<BigDecimal> {
        if (participantCount <= 0) return emptyList()
        val countDecimal = BigDecimal(participantCount)
        val baseAmount = totalAmount.divide(countDecimal, 2, java.math.RoundingMode.DOWN)
        val remainder = totalAmount.subtract(baseAmount.multiply(countDecimal))

        return List(participantCount) { index ->
            if (index == 0) baseAmount.add(remainder) else baseAmount
        }
    }
}

private data class WeightedShare(
    val index: Int,
    var floorCents: Long,
    val fraction: BigDecimal,
)
