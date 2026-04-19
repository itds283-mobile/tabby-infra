package com.chanakanlabs.tabby.exception

import io.micrometer.tracing.Tracer
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.env.Environment
import org.springframework.mock.env.MockEnvironment

/**
 * Regression test: numeric input errors must surface as 400 Bad Request, not 500.
 *
 * Prior bug: raw `BigDecimal(string)` calls in `SyncService` threw uncaught
 * `NumberFormatException`, which bubbled to the generic handler and became a
 * 500 Internal Server Error — masking what was really a client input error.
 */
class GlobalExceptionHandlerTest {

    private fun handler(): GlobalExceptionHandler {
        val env: Environment = MockEnvironment()
        @Suppress("UNCHECKED_CAST")
        val tracerProvider = mockk<ObjectProvider<Tracer>>(relaxed = true) as ObjectProvider<Tracer>
        return GlobalExceptionHandler(env, tracerProvider)
    }

    @Test
    fun `NumberFormatException maps to 400`() {
        val response = handler().handleNumberFormat(NumberFormatException("For input string: \"abc\""))
        assertEquals(400, response.statusCode.value())
        assertEquals("Bad Request", response.body?.error)
    }

    @Test
    fun `BadRequestException maps to 400`() {
        val response = handler().handleBadRequest(BadRequestException("Missing required field: foo"))
        assertEquals(400, response.statusCode.value())
        assertEquals("Bad Request", response.body?.error)
    }
}
