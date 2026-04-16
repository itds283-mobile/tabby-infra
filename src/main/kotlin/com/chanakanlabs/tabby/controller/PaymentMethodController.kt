package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.CreatePaymentMethodRequest
import com.chanakanlabs.tabby.dto.PaymentMethodResponse
import com.chanakanlabs.tabby.dto.UpdatePaymentMethodRequest
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.PaymentMethodService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@Tag(name = "Payment Methods", description = "Endpoints for managing payout/payment methods")
@RestController
@RequestMapping("/payment-methods")
class PaymentMethodController(private val paymentMethodService: PaymentMethodService) {

    @GetMapping
    @Operation(summary = "List payment methods", description = "Retrieve all payment methods for the authenticated user")
    @ApiResponse(responseCode = "200", description = "Payment methods retrieved successfully")
    fun listPaymentMethods(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String
    ): List<PaymentMethodResponse> {
        return paymentMethodService.listPaymentMethods(userId)
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create payment method", description = "Add a new payment method for the authenticated user")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Payment method created successfully"),
        ApiResponse(responseCode = "400", description = "Invalid request payload")
    )
    fun createPaymentMethod(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @Valid @RequestBody request: CreatePaymentMethodRequest
    ): PaymentMethodResponse {
        return paymentMethodService.createPaymentMethod(userId, request)
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update payment method", description = "Update an existing payment method")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Payment method updated successfully"),
        ApiResponse(responseCode = "404", description = "Payment method not found")
    )
    fun updatePaymentMethod(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable id: String,
        @Valid @RequestBody request: UpdatePaymentMethodRequest
    ): PaymentMethodResponse {
        return paymentMethodService.updatePaymentMethod(userId, id, request)
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete payment method", description = "Remove a payment method")
    @ApiResponses(
        ApiResponse(responseCode = "204", description = "Payment method deleted successfully"),
        ApiResponse(responseCode = "404", description = "Payment method not found")
    )
    fun deletePaymentMethod(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable id: String
    ) {
        paymentMethodService.deletePaymentMethod(userId, id)
    }

    @PutMapping("/{id}/set-default")
    @Operation(summary = "Set default payment method", description = "Set a payment method as the user's default payout method")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Default payment method updated"),
        ApiResponse(responseCode = "404", description = "Payment method not found")
    )
    fun setDefault(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable id: String
    ): PaymentMethodResponse {
        return paymentMethodService.setDefault(userId, id)
    }
}
