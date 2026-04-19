package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.ReceiptProcessJobResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.ReceiptOcrJobService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import java.util.UUID

@RestController
@RequestMapping("/receipt")
@Tag(name = "Receipts", description = "Endpoints for processing and recognizing receipts")
class ReceiptController(private val receiptOcrJobService: ReceiptOcrJobService) {

    @PostMapping(
        "/process",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(
        operationId = "enqueueReceiptProcess",
        summary = "Queue receipt OCR",
        description = "Upload a receipt image, store it for background processing, and return a queue job id immediately."
    )
    @ApiResponses(
        ApiResponse(responseCode = "202", description = "Receipt OCR queued successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters")
    )
    fun processReceipt(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @RequestPart("image") file: MultipartFile,
    ): ResponseEntity<ReceiptProcessJobResponse> {
        val response = receiptOcrJobService.enqueueReceiptJob(file, UUID.fromString(userId))
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response)
    }

    @GetMapping("/process/{jobId}")
    @Operation(
        operationId = "getReceiptProcessStatus",
        summary = "Get receipt OCR job status",
        description = "Poll a queued receipt OCR job until it completes or fails."
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Receipt OCR job retrieved successfully"),
        ApiResponse(responseCode = "404", description = "Receipt OCR job not found")
    )
    fun getReceiptProcessStatus(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable jobId: UUID,
    ): ReceiptProcessJobResponse {
        return receiptOcrJobService.getReceiptJobStatus(jobId, UUID.fromString(userId))
    }
}