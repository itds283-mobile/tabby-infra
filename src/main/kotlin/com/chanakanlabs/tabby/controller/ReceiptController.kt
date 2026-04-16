package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.ReceiptProcessResponse
import com.chanakanlabs.tabby.service.ReceiptOcrService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import java.util.concurrent.CompletableFuture

@RestController
@RequestMapping("/receipt")
@Tag(name = "Receipts", description = "Endpoints for processing and recognizing receipts")
class ReceiptController(private val receiptOcrService: ReceiptOcrService) {

    @PostMapping(
        "/process",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Process receipt OCR", description = "Upload a receipt image and extract structured data like items, line totals, item discounts, receipt discounts, quantities, tax or VAT, service charge, and the grand total")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Receipt processed successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters")
    )
    fun processReceipt(@RequestPart("image") file: MultipartFile): CompletableFuture<ReceiptProcessResponse> {
        return receiptOcrService.processReceipt(file)
    }
}