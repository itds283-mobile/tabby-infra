package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

@Schema(description = "Receipt OCR job state returned while a queued receipt is being processed")
enum class ReceiptOcrJobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
}

@Schema(description = "Current status of a queued receipt OCR job")
data class ReceiptProcessJobResponse(
    @field:Schema(description = "Unique identifier for the queued receipt OCR job", example = "7d6ef8da-5ad0-4d29-b01f-2f0c39b54812")
    val jobId: UUID,

    @field:Schema(description = "Current queue state for the receipt job", example = "QUEUED")
    val status: ReceiptOcrJobStatus,

    @field:Schema(description = "Human-readable status message", example = "Receipt processing has been queued.")
    val message: String,

    @field:Schema(description = "Structured receipt data when processing completes successfully", nullable = true)
    val data: ReceiptDataDto? = null,

    @field:Schema(description = "Human-readable failure message when processing fails", nullable = true)
    val errorMessage: String? = null,
)