package com.chanakanlabs.tabby.dto

import com.chanakanlabs.tabby.constant.PaymentMethodType
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.time.LocalDateTime
import java.util.UUID

@Schema(description = "Payment method details")
data class PaymentMethodResponse(
    @field:Schema(description = "Payment method unique identifier")
    val id: UUID,
    @field:Schema(description = "Type of payment method")
    val type: PaymentMethodType,
    @field:Schema(description = "Human-readable label", example = "Kasikorn Bank")
    val label: String,
    @field:Schema(description = "Method-specific details as JSON (account number, phone, etc.)", nullable = true)
    val details: Map<String, Any?>?,
    @field:Schema(description = "Whether this is the user's default payout method")
    val isDefault: Boolean,
    @field:Schema(description = "When the payment method was created")
    val createdAt: LocalDateTime?,
)

@Schema(description = "Request to create a new payment method")
data class CreatePaymentMethodRequest(
    @field:Schema(description = "Type of payment method", example = "PROMPTPAY_PHONE")
    @field:NotNull
    val type: PaymentMethodType,
    @field:Schema(description = "Human-readable label for identification", example = "My PromptPay")
    @field:NotBlank
    val label: String,
    @field:Schema(description = "Method-specific details (e.g. phone number, account number)", nullable = true)
    val details: Map<String, Any?>? = null,
    @field:Schema(description = "Whether to set this as the default payout method", example = "false")
    val isDefault: Boolean = false,
)

@Schema(description = "Request to update an existing payment method")
data class UpdatePaymentMethodRequest(
    @field:Schema(description = "Updated label", example = "Main PromptPay", nullable = true)
    val label: String? = null,
    @field:Schema(description = "Updated details", nullable = true)
    val details: Map<String, Any?>? = null,
    @field:Schema(description = "Whether to set this as the default payout method", nullable = true)
    val isDefault: Boolean? = null,
)
