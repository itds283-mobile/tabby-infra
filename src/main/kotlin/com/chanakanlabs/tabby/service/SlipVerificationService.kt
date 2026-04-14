package com.chanakanlabs.tabby.service

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile

@Service
class SlipVerificationService {
    private val logger = LoggerFactory.getLogger(SlipVerificationService::class.java)

    fun verifySlip(file: MultipartFile): Map<String, Any?> {
        logger.info("Slip/QR verification processing requested — placeholder (Mocked Success)")

        // MOCKED Architecture Placeholder
        // Simulates external bank QR code verification / SlipOK API
        return mapOf(
            "success" to true,
            "message" to "Mock External Slip Verification successful.",
            "data" to mapOf(
                "senderName" to "John Doe",
                "receiverName" to "Creditor P.",
                "date" to "2026-04-08",
                "qrAmount" to 140.0,
                "transactionRef" to "MOCK-TXN-REF-12345"
            )
        )
    }
}