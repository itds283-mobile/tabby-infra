package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import java.math.BigDecimal

@Schema(description = "Individual item extracted from a receipt")
data class ReceiptItemDto(
    @field:Schema(description = "Item name", example = "Pad Thai")
    val name: String,

    @field:Schema(description = "Total line price for the item", example = "120.50")
    val price: BigDecimal,

    @field:Schema(description = "Discount amount applied to this item line", example = "20.00")
    val discountAmount: BigDecimal = BigDecimal.ZERO,

    @field:Min(1)
    @field:Schema(description = "Number of units purchased for this line item", example = "3")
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

    @field:Schema(description = "Tax or VAT amount", example = "45.00")
    val taxAmount: BigDecimal = BigDecimal.ZERO,

    @field:Schema(
        description = "Whether VAT is already included in the printed item and subtotal prices",
        example = "true",
    )
    val vatInclusive: Boolean = true,

    @field:Schema(description = "Service charge amount", example = "30.00")
    val serviceChargeAmount: BigDecimal = BigDecimal.ZERO,

    @field:Schema(description = "Receipt-level discount amount", example = "50.00")
    val discountAmount: BigDecimal = BigDecimal.ZERO,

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