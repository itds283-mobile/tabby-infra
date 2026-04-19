package com.chanakanlabs.tabby.security

import jakarta.servlet.FilterChain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

class RateLimitingFilterTest {

    @Test
    fun `uses authenticated user key for USER_OR_IP policies`() {
        val service = mockk<RateLimitPolicyService>()
        val clientKeySlot = slot<String>()
        val policyKeySlot = slot<String>()
        val strategySlot = slot<RateLimitStrategy>()
        every {
            service.checkRequest(
                policyKey = capture(policyKeySlot),
                strategy = capture(strategySlot),
                clientKey = capture(clientKeySlot),
            )
        } returns RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        val filter = RateLimitingFilter(service)

        val request = MockHttpServletRequest("POST", "/sync/pull")
        request.remoteAddr = "127.0.0.1"
        request.addHeader("X-Forwarded-For", "203.0.113.50")
        val response = MockHttpServletResponse()
        val chain = CountingFilterChain()

        val principal = UserPrincipal("user-123", "u@example.com")
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, emptyList())

        try {
            filter.doFilter(request, response, chain)
        } finally {
            SecurityContextHolder.clearContext()
        }

        assertEquals(1, chain.calls)
        assertEquals("sync.pull", policyKeySlot.captured)
        assertEquals(RateLimitStrategy.SLIDING_WINDOW, strategySlot.captured)
        assertEquals("user-123", clientKeySlot.captured)
    }

    @Test
    fun `uses forwarded ip for IP_ONLY policies and returns 429 when blocked`() {
        val service = mockk<RateLimitPolicyService>()
        val clientKeySlot = slot<String>()
        val policyKeySlot = slot<String>()
        val strategySlot = slot<RateLimitStrategy>()
        every {
            service.checkRequest(
                policyKey = capture(policyKeySlot),
                strategy = capture(strategySlot),
                clientKey = capture(clientKeySlot),
            )
        } returns RateLimitDecision(allowed = false, retryAfterSeconds = 1)
        val filter = RateLimitingFilter(service)

        val request = MockHttpServletRequest("POST", "/guest/calculate")
        request.remoteAddr = "127.0.0.1"
        request.addHeader("X-Forwarded-For", "198.51.100.10, 10.0.0.1")
        val response = MockHttpServletResponse()
        val chain = CountingFilterChain()

        filter.doFilter(request, response, chain)

        assertEquals(0, chain.calls)
        assertEquals(429, response.status)
        assertEquals("1", response.getHeader("Retry-After"))
        assertTrue(response.contentAsString.contains("Rate limit exceeded"))

        assertEquals("guest.calculate", policyKeySlot.captured)
        assertEquals(RateLimitStrategy.SLIDING_WINDOW, strategySlot.captured)
        assertEquals("198.51.100.10", clientKeySlot.captured)
    }

    private class CountingFilterChain : FilterChain {
        var calls: Int = 0

        override fun doFilter(request: jakarta.servlet.ServletRequest?, response: jakarta.servlet.ServletResponse?) {
            calls += 1
        }
    }
}