package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.CreatePaymentMethodRequest
import com.chanakanlabs.tabby.dto.PaymentMethodResponse
import com.chanakanlabs.tabby.dto.UpdatePaymentMethodRequest
import com.chanakanlabs.tabby.entity.PaymentMethod
import com.chanakanlabs.tabby.exception.ForbiddenException
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.PaymentMethodRepository
import com.chanakanlabs.tabby.repository.UserRepository
import tools.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PaymentMethodService(
    private val paymentMethodRepository: PaymentMethodRepository,
    private val userRepository: UserRepository,
    private val objectMapper: ObjectMapper,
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

        val paymentMethod = PaymentMethod().apply {
            this.user = user
            this.type = request.type
            this.label = request.label.trim()
            this.details = request.details?.let { objectMapper.valueToTree(it) }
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

        request.label?.let { paymentMethod.label = it.trim() }
        request.details?.let { paymentMethod.details = objectMapper.valueToTree(it) }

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

    private fun toResponse(entity: PaymentMethod): PaymentMethodResponse {
        @Suppress("UNCHECKED_CAST")
        val details: Map<String, Any?>? = entity.details?.let {
            objectMapper.convertValue(it, Map::class.java) as? Map<String, Any?>
        }

        return PaymentMethodResponse(
            id = entity.id!!,
            type = entity.type,
            label = entity.label,
            details = details,
            isDefault = entity.isDefault,
            createdAt = entity.createdAt,
        )
    }
}
