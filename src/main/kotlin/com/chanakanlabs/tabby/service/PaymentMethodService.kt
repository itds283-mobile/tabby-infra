package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.constant.PaymentMethodType
import com.chanakanlabs.tabby.dto.CreatePaymentMethodRequest
import com.chanakanlabs.tabby.dto.PaymentMethodResponse
import com.chanakanlabs.tabby.dto.UpdatePaymentMethodRequest
import com.chanakanlabs.tabby.entity.PaymentMethod
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.PaymentMethodRepository
import com.chanakanlabs.tabby.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PaymentMethodService(
    private val paymentMethodRepository: PaymentMethodRepository,
    private val userRepository: UserRepository,
) {

    @Transactional(readOnly = true)
    fun listPaymentMethods(userId: String): List<PaymentMethodResponse> {
        val userUuid = UUID.fromString(userId)
        return paymentMethodRepository.findByUserId(userUuid)
            .sortedByDescending { it.createdAt }
            .map { toResponse(it) }
    }

    @Transactional
    fun createPaymentMethod(userId: String, request: CreatePaymentMethodRequest): PaymentMethodResponse {
        val userUuid = UUID.fromString(userId)
        val user = userRepository.findById(userUuid)
            .orElseThrow { UnauthorizedException("User session is no longer valid.") }
        val normalizedDetails = normalizePaymentMethodDetails(request.type, request.details)

        val paymentMethod = PaymentMethod().apply {
            this.user = user
            this.type = request.type
            this.label = request.label.trim()
            this.details = normalizedDetails
            this.isDefault = request.isDefault
        }

        // If the new method is set as default, unset all others
        if (request.isDefault) {
            clearDefaults(userUuid)
        }

        val saved = paymentMethodRepository.save(paymentMethod)
        return toResponse(saved)
    }

    @Transactional
    fun updatePaymentMethod(userId: String, methodId: String, request: UpdatePaymentMethodRequest): PaymentMethodResponse {
        val userUuid = UUID.fromString(userId)
        val methodUuid = UUID.fromString(methodId)

        val paymentMethod = paymentMethodRepository.findByUserIdAndId(userUuid, methodUuid)
            ?: throw NotFoundException("Payment method not found")

        val normalizedDetails = request.details?.let { normalizePaymentMethodDetails(paymentMethod.type, it) }
        request.label?.let { paymentMethod.label = it.trim() }
        request.details?.let { paymentMethod.details = normalizedDetails }

        if (request.isDefault == true) {
            clearDefaults(userUuid)
            paymentMethod.isDefault = true
        } else if (request.isDefault == false) {
            paymentMethod.isDefault = false
        }

        val saved = paymentMethodRepository.save(paymentMethod)
        return toResponse(saved)
    }

    @Transactional
    fun deletePaymentMethod(userId: String, methodId: String) {
        val userUuid = UUID.fromString(userId)
        val methodUuid = UUID.fromString(methodId)

        val paymentMethod = paymentMethodRepository.findByUserIdAndId(userUuid, methodUuid)
            ?: throw NotFoundException("Payment method not found")

        paymentMethodRepository.delete(paymentMethod)
    }

    @Transactional
    fun setDefault(userId: String, methodId: String): PaymentMethodResponse {
        val userUuid = UUID.fromString(userId)
        val methodUuid = UUID.fromString(methodId)

        val paymentMethod = paymentMethodRepository.findByUserIdAndId(userUuid, methodUuid)
            ?: throw NotFoundException("Payment method not found")

        clearDefaults(userUuid)
        paymentMethod.isDefault = true

        val saved = paymentMethodRepository.save(paymentMethod)
        return toResponse(saved)
    }

    private fun clearDefaults(userId: UUID) {
        val currentDefaults = paymentMethodRepository.findByUserIdAndIsDefaultTrue(userId)
        for (method in currentDefaults) {
            method.isDefault = false
            paymentMethodRepository.save(method)
        }
    }

    private fun normalizePaymentMethodDetails(
        type: PaymentMethodType,
        details: Map<String, Any?>?,
    ): Map<String, Any?>? {
        if (details == null || details.isEmpty()) {
            return null
        }

        return when (type) {
            PaymentMethodType.PROMPTPAY_PHONE -> {
                val promptPayId = extractString(details, "promptPayId")
                    ?: throw ForbiddenException("PromptPay phone details are required.")
                validatePromptPayPhone(promptPayId)
                mapOf("promptPayId" to promptPayId)
            }
            PaymentMethodType.PROMPTPAY_QR -> {
                val promptPayId = extractString(details, "promptPayId")
                    ?: throw ForbiddenException("PromptPay QR details are required.")
                validatePromptPayQr(promptPayId)
                mapOf("promptPayId" to promptPayId)
            }
            PaymentMethodType.PROMPTPAY_EWALLET -> {
                val promptPayId = extractString(details, "promptPayId")
                    ?: throw ForbiddenException("PromptPay e-wallet details are required.")
                validatePromptPayEWallet(promptPayId)
                mapOf("promptPayId" to promptPayId)
            }
            PaymentMethodType.BANK_ACCOUNT -> {
                val bankCode = extractString(details, "bankCode")
                    ?: extractString(details, "bank_code")
                    ?: throw ForbiddenException("Bank code is required for bank payout methods.")
                val accountNumber = extractString(details, "accountNumber")
                    ?: extractString(details, "account_number")
                    ?: throw ForbiddenException("Account number is required for bank payout methods.")

                if (!Regex("^\\d{3}$").matches(bankCode)) {
                    throw ForbiddenException("Bank code must be 3 digits.")
                }
                if (!Regex("^\\d{1,40}$").matches(accountNumber)) {
                    throw ForbiddenException("Account number must contain 1 to 40 digits.")
                }

                mapOf(
                    "bankCode" to bankCode,
                    "accountNumber" to accountNumber,
                )
            }
        }
    }

    private fun extractString(details: Map<String, Any?>, key: String): String? {
        val value = details[key] ?: return null
        val stringValue = value.toString().trim()
        return stringValue.takeIf { it.isNotEmpty() }
    }

    private fun validatePromptPayPhone(promptPayId: String) {
        if (!Regex("^0\\d{9}$").matches(promptPayId)) {
            throw ForbiddenException("PromptPay phone number must be 10 digits and start with 0.")
        }
    }

    private fun validatePromptPayQr(promptPayId: String) {
        if (!Regex("^0\\d{9}$").matches(promptPayId) && !Regex("^\\d{13}$").matches(promptPayId)) {
            throw ForbiddenException("PromptPay QR IDs must be a 10-digit phone number or 13-digit identity number.")
        }
    }

    private fun validatePromptPayEWallet(promptPayId: String) {
        if (!Regex("^\\d{15}$").matches(promptPayId)) {
            throw ForbiddenException("PromptPay e-wallet ID must be 15 digits.")
        }
    }

    private fun toResponse(entity: PaymentMethod): PaymentMethodResponse {
        return PaymentMethodResponse(
            id = entity.id!!,
            type = entity.type,
            label = entity.label,
            details = entity.details?.toMap(),
            isDefault = entity.isDefault,
            createdAt = entity.createdAt,
        )
    }
}
