package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.ReceiptProcessJobResponse
import com.chanakanlabs.tabby.service.ReceiptOcrJobService
import com.chanakanlabs.tabby.dto.SlipVerificationResponse
import com.chanakanlabs.tabby.service.SlipVerificationService
import com.chanakanlabs.tabby.dto.GuestCalculateRequest
import com.chanakanlabs.tabby.dto.GuestCalculateResponse
import com.chanakanlabs.tabby.service.TabService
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
@RequestMapping("/guest")
@Tag(name = "Guest", description = "Stateless operations allowing unauthorized users to perform utility functions")
class GuestController(
    private val receiptOcrJobService: ReceiptOcrJobService,
    private val slipVerificationService: SlipVerificationService,
    private val tabService: TabService
) {

    // Stateless Receipt OCR execution for Guests
    @PostMapping(
        "/receipt/process",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(
        operationId = "enqueueGuestReceiptProcess",
        summary = "Queue receipt OCR (Guest)",
        description = "Upload a receipt image without requiring authorization, store it for background processing, and return a queue job id immediately."
    )
    @ApiResponses(
        ApiResponse(responseCode = "202", description = "Receipt OCR queued successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters")
    )
    fun processReceiptGuest(@RequestPart("image") file: MultipartFile): ResponseEntity<ReceiptProcessJobResponse> {
        val response = receiptOcrJobService.enqueueReceiptJob(file, null)
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response)
    }

    @GetMapping("/receipt/process/{jobId}")
    @Operation(
        operationId = "getGuestReceiptProcessStatus",
        summary = "Get receipt OCR job status (Guest)",
        description = "Poll a queued guest receipt OCR job until it completes or fails."
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Receipt OCR job retrieved successfully"),
        ApiResponse(responseCode = "404", description = "Receipt OCR job not found")
    )
    fun getReceiptProcessStatusGuest(@PathVariable jobId: UUID): ReceiptProcessJobResponse {
        return receiptOcrJobService.getReceiptJobStatus(jobId, null)
    }

    // Stateless Slip/QR verification execution for Guests
    @PostMapping(
        "/slip/verify",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Verify Slip (Guest)", description = "Verify a payment slip using a QR code snapshot without requiring authorization")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Slip verified successfully"),
        ApiResponse(responseCode = "400", description = "Invalid slip or parameters")
    )
    fun verifySlipGuest(@RequestPart("image") file: MultipartFile): SlipVerificationResponse {
        return slipVerificationService.verifySlip(file)
    }

    // Stateless calculation for Guests.
    // Given a list of items and assignees, it returns the splits.
    // It does not save anything to the database since Guests cannot create persistable tabs.
    @PostMapping("/calculate")
    @Operation(summary = "Calculate Splits (Guest)", description = "Calculate a bill split based on items and assignees statelessly without saving")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Split calculated successfully"),
        ApiResponse(responseCode = "400", description = "Invalid input request")
    )
    fun calculateSplitsGuest(@RequestBody request: GuestCalculateRequest): GuestCalculateResponse {
        return tabService.calculateStatelessSplits(request)
    }
}