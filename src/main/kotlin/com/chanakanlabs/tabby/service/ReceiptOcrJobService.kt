package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.config.ReceiptOcrQueueConfig
import com.chanakanlabs.tabby.dto.ReceiptDataDto
import com.chanakanlabs.tabby.dto.ReceiptOcrJobStatus
import com.chanakanlabs.tabby.dto.ReceiptProcessJobResponse
import com.chanakanlabs.tabby.entity.ReceiptOcrJob
import com.chanakanlabs.tabby.entity.ReceiptOcrJobPayload
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.repository.ReceiptOcrJobPayloadRepository
import com.chanakanlabs.tabby.repository.ReceiptOcrJobRepository
import org.slf4j.LoggerFactory
import org.springframework.amqp.AmqpException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@Service
class ReceiptOcrJobService(
    private val receiptOcrJobRepository: ReceiptOcrJobRepository,
    private val receiptOcrJobPayloadRepository: ReceiptOcrJobPayloadRepository,
    private val rabbitTemplate: RabbitTemplate,
    private val objectMapper: ObjectMapper,
    private val receiptOcrService: ReceiptOcrService,
) {
    private val logger = LoggerFactory.getLogger(ReceiptOcrJobService::class.java)

    fun enqueueReceiptJob(
        file: MultipartFile,
        submittedByUserId: UUID?,
    ): ReceiptProcessJobResponse {
        val jobId = UUID.randomUUID()
        val originalFilename = file.originalFilename?.takeIf { it.isNotBlank() } ?: "receipt.jpg"
        val contentType = file.contentType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"

        val job = ReceiptOcrJob().apply {
            id = jobId
            this.submittedByUserId = submittedByUserId
            status = ReceiptOcrJobStatus.QUEUED
            statusMessage = "Receipt processing has been queued."
            errorMessage = null
            this.originalFilename = originalFilename
            this.contentType = contentType
            receiptDataJson = null
        }
        receiptOcrJobRepository.saveAndFlush(job)

        val payload = ReceiptOcrJobPayload().apply {
            this.jobId = jobId
            this.imageBytes = file.bytes
        }
        receiptOcrJobPayloadRepository.saveAndFlush(payload)

        return try {
            rabbitTemplate.convertAndSend(
                ReceiptOcrQueueConfig.EXCHANGE_NAME,
                ReceiptOcrQueueConfig.ROUTING_KEY,
                jobId.toString(),
            )

            job.toResponse()
        } catch (ex: AmqpException) {
            val message = "Receipt processing queue is unavailable."
            markFailed(jobId, message)
            logger.error("Failed to enqueue receipt OCR job {}", jobId, ex)
            throw ResponseStatusException(HttpStatus.BAD_GATEWAY, message, ex)
        }
    }

    fun getReceiptJobStatus(
        jobId: UUID,
        submittedByUserId: UUID?,
    ): ReceiptProcessJobResponse {
        val job = resolveAccessibleJob(jobId, submittedByUserId)
            ?: throw NotFoundException("Receipt processing job not found.")

        return job.toResponse()
    }

    fun processQueuedJob(jobId: UUID) {
        val job = receiptOcrJobRepository.findById(jobId).orElse(null) ?: run {
            logger.warn("Received receipt OCR job {} but no job row exists", jobId)
            return
        }

        if (job.status == ReceiptOcrJobStatus.COMPLETED || job.status == ReceiptOcrJobStatus.FAILED) {
            logger.info("Skipping receipt OCR job {} because it is already {}", jobId, job.status)
            return
        }

        try {
            updateStatus(jobId, ReceiptOcrJobStatus.PROCESSING, "Performing OCR.")

            val payload = receiptOcrJobPayloadRepository.findById(jobId).orElseThrow {
                NotFoundException("Receipt processing payload not found.")
            }

            val response = receiptOcrService.processReceipt(
                imageBytes = payload.imageBytes,
                originalFilename = job.originalFilename,
            ) { statusMessage ->
                updateStatus(jobId, ReceiptOcrJobStatus.PROCESSING, statusMessage)
            }

            val receiptData = response.data
                ?: throw IllegalStateException("Receipt processing completed without structured data.")

            markCompleted(jobId, response.message, receiptData)
            logger.info("Receipt OCR job {} completed successfully", jobId)
        } catch (ex: Exception) {
            val message = sanitizeFailureMessage(ex)
            markFailed(jobId, message)
            logger.error("Receipt OCR job {} failed", jobId, ex)
        }
    }

    fun updateStatus(
        jobId: UUID,
        status: ReceiptOcrJobStatus,
        message: String,
    ) {
        val job = receiptOcrJobRepository.findById(jobId).orElse(null) ?: return
        job.status = status
        job.statusMessage = message
        receiptOcrJobRepository.save(job)
    }

    fun markCompleted(
        jobId: UUID,
        message: String,
        receiptData: ReceiptDataDto,
    ) {
        val job = receiptOcrJobRepository.findById(jobId).orElse(null) ?: return
        job.status = ReceiptOcrJobStatus.COMPLETED
        job.statusMessage = message
        job.errorMessage = null
        job.receiptDataJson = objectMapper.writeValueAsString(receiptData)
        receiptOcrJobRepository.save(job)
    }

    fun markFailed(
        jobId: UUID,
        message: String,
    ) {
        val job = receiptOcrJobRepository.findById(jobId).orElse(null) ?: return
        job.status = ReceiptOcrJobStatus.FAILED
        job.statusMessage = message
        job.errorMessage = message
        receiptOcrJobRepository.save(job)
    }

    private fun resolveAccessibleJob(
        jobId: UUID,
        submittedByUserId: UUID?,
    ): ReceiptOcrJob? {
        return if (submittedByUserId == null) {
            receiptOcrJobRepository.findByIdAndSubmittedByUserIdIsNull(jobId)
        } else {
            receiptOcrJobRepository.findByIdAndSubmittedByUserId(jobId, submittedByUserId)
        }
    }

    private fun sanitizeFailureMessage(error: Exception): String {
        val responseStatusException = error as? ResponseStatusException
        val reason = responseStatusException?.reason?.trim()
        if (!reason.isNullOrEmpty()) {
            return reason
        }

        val message = error.message?.trim()
        if (!message.isNullOrEmpty()) {
            return message
        }

        return "Receipt processing failed."
    }

    private fun ReceiptOcrJob.toResponse(): ReceiptProcessJobResponse {
        return ReceiptProcessJobResponse(
            jobId = id ?: throw IllegalStateException("Receipt OCR job id is missing."),
            status = status,
            message = statusMessage,
            data = receiptDataJson?.let { objectMapper.readValue(it, ReceiptDataDto::class.java) },
            errorMessage = errorMessage,
        )
    }
}