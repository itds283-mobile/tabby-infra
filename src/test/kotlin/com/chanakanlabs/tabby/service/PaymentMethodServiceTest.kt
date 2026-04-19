package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.constant.PaymentMethodType
import com.chanakanlabs.tabby.dto.CreatePaymentMethodRequest
import com.chanakanlabs.tabby.dto.UpdatePaymentMethodRequest
import com.chanakanlabs.tabby.entity.PaymentMethod
import com.chanakanlabs.tabby.entity.User
import com.chanakanlabs.tabby.repository.PaymentMethodRepository
import com.chanakanlabs.tabby.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.Optional
import java.util.UUID

class PaymentMethodServiceTest {

    private val paymentMethodRepository = mockk<PaymentMethodRepository>(relaxed = true)
    private val userRepository = mockk<UserRepository>()

    private val service = PaymentMethodService(
        paymentMethodRepository = paymentMethodRepository,
        userRepository = userRepository,
    )

    private val userId = UUID.randomUUID()

    private fun userFixture(): User {
        return User().apply {
            id = userId
            email = "me@example.com"
            passwordHash = "hash"
            fullName = "Test User"
        }
    }

    @Test
    fun `createPaymentMethod persists structured details as a map`() {
        val request = CreatePaymentMethodRequest(
            type = PaymentMethodType.PROMPTPAY_PHONE,
            label = "PromptPay",
            details = mapOf(
                "phoneNumber" to "0812345678",
                "bankCode" to "KBANK",
            ),
            isDefault = false,
        )

        every { userRepository.findById(userId) } returns Optional.of(userFixture())

        val saved = slot<PaymentMethod>()
        every { paymentMethodRepository.save(capture(saved)) } answers {
            saved.captured.apply {
                if (id == null) {
                    id = UUID.randomUUID()
                }
            }
        }

        val result = service.createPaymentMethod(userId.toString(), request)

        assertEquals(request.details, saved.captured.details)
        assertEquals(request.details, result.details)
        assertNotNull(result.id)
    }

    @Test
    fun `updatePaymentMethod replaces structured details with a map`() {
        val existing = PaymentMethod().apply {
            id = UUID.randomUUID()
            user = userFixture()
            type = PaymentMethodType.BANK_ACCOUNT
            label = "Old"
            details = mapOf("accountNumber" to "000")
            isDefault = false
        }

        every { paymentMethodRepository.findByUserIdAndId(userId, existing.id!!) } returns existing

        val saved = slot<PaymentMethod>()
        every { paymentMethodRepository.save(capture(saved)) } answers { saved.captured }

        val result = service.updatePaymentMethod(
            userId = userId.toString(),
            methodId = existing.id!!.toString(),
            request = UpdatePaymentMethodRequest(
                label = "New label",
                details = mapOf("accountNumber" to "1234567890"),
            ),
        )

        assertEquals("New label", result.label)
        assertEquals(mapOf("accountNumber" to "1234567890"), result.details)
        assertEquals(mapOf("accountNumber" to "1234567890"), saved.captured.details)
    }

    @Test
    fun `createPaymentMethod rejects invalid PromptPay phone numbers`() {
        every { userRepository.findById(userId) } returns Optional.of(userFixture())

        val request = CreatePaymentMethodRequest(
            type = PaymentMethodType.PROMPTPAY_PHONE,
            label = "PromptPay",
            details = mapOf("promptPayId" to "123"),
            isDefault = false,
        )

        assertThrows(RuntimeException::class.java) {
            service.createPaymentMethod(userId.toString(), request)
        }
    }

    @Test
    fun `createPaymentMethod rejects invalid bank account details`() {
        every { userRepository.findById(userId) } returns Optional.of(userFixture())

        val request = CreatePaymentMethodRequest(
            type = PaymentMethodType.BANK_ACCOUNT,
            label = "Bank",
            details = mapOf("bankCode" to "12", "accountNumber" to "abc"),
            isDefault = false,
        )

        assertThrows(RuntimeException::class.java) {
            service.createPaymentMethod(userId.toString(), request)
        }
    }

    @Test
    fun `setDefault clears previous defaults before promoting the selected method`() {
        val first = PaymentMethod().apply {
            id = UUID.randomUUID()
            user = userFixture()
            type = PaymentMethodType.PROMPTPAY_QR
            label = "First"
            details = mapOf("promptPayId" to "0812345678")
            isDefault = true
        }
        val second = PaymentMethod().apply {
            id = UUID.randomUUID()
            user = userFixture()
            type = PaymentMethodType.PROMPTPAY_QR
            label = "Second"
            details = mapOf("promptPayId" to "1100599000373")
            isDefault = false
        }

        every { paymentMethodRepository.findByUserIdAndId(userId, second.id!!) } returns second
        every { paymentMethodRepository.findByUserIdAndIsDefaultTrue(userId) } returns listOf(first)

        val saved = slot<PaymentMethod>()
        every { paymentMethodRepository.save(capture(saved)) } answers { saved.captured }

        val result = service.setDefault(userId.toString(), second.id!!.toString())

        assertEquals(second.id, result.id)
        assertFalse(first.isDefault)
        assertEquals(true, second.isDefault)
    }
}