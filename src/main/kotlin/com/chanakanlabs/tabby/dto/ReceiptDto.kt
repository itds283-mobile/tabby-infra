package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import java.math.BigDecimal

@Schema(description = "Individual item extracted from a receipt")
data class ReceiptItemDto(
    @field:Schema(description = "Item name", example = "Pad Thai")
    val name: String,

    @field:Schema(description = "Item price", example = "120.50")
    val price: BigDecimal,

    @field:Schema(description = "Item quantity", example = "1")
    val quantity: Int = 1,
)

@Schema(description = "Structured receipt data extracted from OCR")
data class ReceiptDataDto(
    @field:Schema(description = "Merchant name", example = "Suki Teenoi")
    val merchantName: String,

    @field:Schema(description = "Receipt date", example = "2026-03-09")
    val date: String,

    @field:Valid
    val items: List<ReceiptItemDto> = emptyList(),

    @field:Schema(description = "Total bill amount", example = "450.00")
    val totalBill: BigDecimal,
)

@Schema(description = "Response returned after processing a receipt image")
data class ReceiptProcessResponse(
    @field:Schema(description = "Whether the receipt was processed successfully", example = "true")
    val success: Boolean = true,

    @field:Schema(description = "Human-readable status message", example = "Receipt processed successfully.")
    val message: String,

    @field:Schema(description = "Structured receipt data", nullable = true)
    val data: ReceiptDataDto? = null,
)