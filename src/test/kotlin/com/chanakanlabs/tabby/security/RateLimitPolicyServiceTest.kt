package com.chanakanlabs.tabby.security

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RateLimitPolicyServiceTest {

    @Test
    fun `sync pull sliding window blocks request over limit`() {
        val service = RateLimitPolicyService()
        val key = "user-1"

        repeat(60) {
            val decision = service.checkRequest(
                policyKey = "sync.pull",
                strategy = RateLimitStrategy.SLIDING_WINDOW,
                clientKey = key,
            )
            assertTrue(decision.allowed)
        }

        val blocked = service.checkRequest(
            policyKey = "sync.pull",
            strategy = RateLimitStrategy.SLIDING_WINDOW,
            clientKey = key,
        )

        assertFalse(blocked.allowed)
        assertTrue(blocked.retryAfterSeconds >= 1)
    }

    @Test
    fun `auth failure throttle blocks after max failures and resets on success`() {
        val service = AuthFailureThrottleService()
        val remoteKey = "10.0.0.9"

        repeat(5) {
            service.recordFailedAttempt(remoteKey)
        }

        val blocked = service.isBlocked(remoteKey)
        assertFalse(blocked.allowed)
        assertTrue(blocked.retryAfterSeconds >= 1)

        service.reset(remoteKey)

        val allowed = service.isBlocked(remoteKey)
        assertTrue(allowed.allowed)
    }
}