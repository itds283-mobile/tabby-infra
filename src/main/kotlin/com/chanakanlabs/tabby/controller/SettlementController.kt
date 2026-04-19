package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.SettlementResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.SettlementService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/settlements")
@Tag(name = "Settlements", description = "Endpoints for managing and resolving settlements between users")
class SettlementController(private val settlementService: SettlementService) {

    @PostMapping("/{id}/mark-paid")
    @Operation(summary = "Mark settlement as paid manually", description = "Allows a creditor to manually mark a settlement/debt as paid")
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Settlement marked as paid",
            content = [Content(schema = Schema(implementation = SettlementResponse::class))]
        ),
        ApiResponse(responseCode = "403", description = "User not authorized to settle this debt"),
        ApiResponse(responseCode = "404", description = "Settlement not found")
    )
    fun markPaid(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @PathVariable id: String
    ): SettlementResponse {
        // Authenticated Creditor marks cash as paid manualy
        return settlementService.markSettled(userId, id)
    }
    
    @PostMapping(
        "/{id}/pay-via-slip",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Pay settlement via slip", description = "Debtor uploads a payment slip to verify and auto-settle the debt")
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Slip validated and settlement marked as paid",
            content = [Content(schema = Schema(implementation = SettlementResponse::class))]
        ),
        ApiResponse(responseCode = "400", description = "Invalid slip, amount mismatch, or bad parameters"),
        ApiResponse(responseCode = "403", description = "User not authorized"),
        ApiResponse(responseCode = "404", description = "Settlement not found")
    )
    fun payViaSlip(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @PathVariable id: String,
        @RequestPart("image") file: MultipartFile
    ): SettlementResponse {
        // Authenticated Debtor uploads slip to automatically verify and settle
        return settlementService.payViaSlip(userId, id, file)
    }

    @GetMapping
    @Operation(summary = "Get settlement history", description = "Retrieve a list of past and pending settlements for the authenticated user")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved settlement history")
    fun getHistory(@Parameter(hidden = true) @CurrentUser("userId") userId: String): List<SettlementResponse> {
        return settlementService.getHistory(userId)
    }
}
