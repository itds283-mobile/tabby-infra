package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.config.ReceiptOcrQueueConfig
import org.slf4j.LoggerFactory
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ReceiptOcrJobProcessor(
    private val receiptOcrJobService: ReceiptOcrJobService,
) {
    private val logger = LoggerFactory.getLogger(ReceiptOcrJobProcessor::class.java)

    @RabbitListener(
        queues = [ReceiptOcrQueueConfig.QUEUE_NAME],
        concurrency = "\${tabby.rate-limit.ocr.worker-concurrency:2}",
    )
    fun processReceiptJob(jobIdText: String) {
        val jobId = runCatching { UUID.fromString(jobIdText.trim()) }.getOrNull()
        if (jobId == null) {
            logger.warn("Ignoring receipt OCR job with invalid job id payload: {}", jobIdText)
            return
        }

        receiptOcrJobService.processQueuedJob(jobId)
    }
}