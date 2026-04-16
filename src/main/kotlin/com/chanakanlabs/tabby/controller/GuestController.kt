package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.ReceiptProcessResponse
import com.chanakanlabs.tabby.service.ReceiptOcrService
import com.chanakanlabs.tabby.dto.SlipVerificationResponse
import com.chanakanlabs.tabby.service.SlipVerificationService
import com.chanakanlabs.tabby.dto.GuestCalculateRequest
import com.chanakanlabs.tabby.dto.GuestCalculateResponse
import com.chanakanlabs.tabby.service.TabService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import java.util.concurrent.CompletableFuture

@RestController
@RequestMapping("/guest")
@Tag(name = "Guest", description = "Stateless operations allowing unauthorized users to perform utility functions")
class GuestController(
    private val receiptOcrService: ReceiptOcrService,
    private val slipVerificationService: SlipVerificationService,
    private val tabService: TabService
) {

    // Stateless Receipt OCR execution for Guests
    @PostMapping(
        "/receipt/process",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Process receipt OCR (Guest)", description = "Perform OCR extraction on a receipt without requiring authorization and return items, item discounts, receipt discounts, quantities, tax or VAT, service charge, and the grand total")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Receipt processed successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters")
    )
    fun processReceiptGuest(@RequestPart("image") file: MultipartFile): CompletableFuture<ReceiptProcessResponse> {
        return receiptOcrService.processReceipt(file)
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